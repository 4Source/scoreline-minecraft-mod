#!/usr/bin/env bash
# Client startup check: starts a real client once and takes it through five steps; four take a screenshot of the TAB
# list, the first of them also one of the stat picker, the last one of each tab of the settings screen.
#   vanilla      joins a vanilla server: the list without stat columns, and no stats_request sent
#   modded       joins a server with Scoreline and 1 mock player: the list with stat columns, then modded-picker.png,
#                the stat picker for column 3 searched for "Example Mod", whose stats only the server has
#   modded-objective  joins the same server again, now with 4 mock players, a number objective "Kills" and 1 spectator
#   modded-many  joins the same server again, now with 45 mock players: 20 of them, five rows down, the scroll bar;
#                then modded-many-narrow.png, in a narrower window, which leaves stat columns out
#   settings     creates a singleplayer world and opens the settings screen: settings-1.png (General, the stat columns'
#                group open), settings-2.png (Server), settings-3.png (the stat picker for column 3), then 30 made-up
#                settings: settings-4.png (top), settings-5.png (scrolled), settings-6.png (scrolled, in a narrower
#                window, no description panel)
# The client's settings file chooses six stat columns, so the headers show icons; the fourth is Example Mod's balance,
# which the client lacks: the server with Scoreline names it in its hello, the singleplayer world leaves it out.
# The server with Scoreline moves on to the next step's mock players each time the client leaves it.
# The screenshots and the logs land in build/client-check/; a person looks at the screenshots. The check fails when
# a step logs "failed" or never logs "ok", when the client did not log "Scoreline <version> loaded", when the
# vanilla step sent a stats_request, when a modded step received no stats_response, when the modded step left no
# screenshot of the stat picker, when the settings step left fewer than six screenshots, when mod loading warned about Scoreline (other mods' warnings are only listed), or at
# once on a mod loading error: FML logs that it failed to start (a missing dependency) or the game writes a crash
# report (a later error).
# The vanilla server jar is downloaded once from Mojang into build/client-check-server/<version>; starting it accepts
# its EULA. On Linux without a display the client runs under xvfb-run (packages xvfb and mesa-utils).
# CLIENT_CHECK_START_SECONDS (default 300) bounds a server's start, CLIENT_CHECK_CLIENT_SECONDS (default 1800) the
# client with all its steps.
set -euo pipefail

# Go to the project root
cd "$(dirname "$0")/.."

minecraft=$(grep '^minecraft_version=' gradle.properties | cut -d= -f2)
out=build/client-check
vanillaDir=build/client-check-server/$minecraft
moddedDir=neoforge/runs/screenshot-server
screenshots=neoforge/runs/clientcheck/screenshots
crashReports=neoforge/runs/clientcheck/crash-reports
startSeconds=${CLIENT_CHECK_START_SECONDS:-300}
clientSeconds=${CLIENT_CHECK_CLIENT_SECONDS:-1800}
# ClientCheck names the same ports
vanillaPort=25601
moddedPort=25602
failures=()
# Other mods' load warnings, listed in the result without failing it
otherModWarnings=()
# The client's steps, in the order ClientCheck runs them
steps=(vanilla modded modded-objective modded-many settings)

# Records a failed check and carries on, so one run shows every result
fail() {
    echo "Client check failed: $1"
    failures+=("$1")
}

# Stops the script at once; for problems after which no step can run
abort() {
    echo "Client check failed: $1"
    exit 1
}

# Ends a client that is still running: its Gradle run and the game, which Gradle starts as a process of its own.
# timeout passes the signal on, but xvfb-run does not, so both are also ended by their arguments; Git Bash on
# Windows has no pkill, so PowerShell does it there
# $1 PID of the client's command
endClient() {
    kill "$1" 2> /dev/null || true
    if command -v pkill > /dev/null; then
        pkill -f -- ':neoforge:runClientCheck' 2> /dev/null || true
        pkill -f -- 'clientCheckRun' 2> /dev/null || true
    else
        powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*:neoforge:runClientCheck*' -or \$_.CommandLine -like '*clientCheckRun*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" 2> /dev/null || true
    fi
}

# Waits until a server's log has a line, or the server process ended, or the start limit passed
# $1 log file, $2 fixed string to wait for, $3 server PID
waitFor() {
    for ((waited = 0; waited < startSeconds; waited++)); do
        grep -qF -- "$2" "$1" 2> /dev/null && return 0
        kill -0 "$3" 2> /dev/null || return 1
        sleep 1
    done
    return 1
}

# Prints the first crash report the client wrote after a file, or nothing
# $1 the file
newCrashReport() {
    find "$crashReports" -name 'crash-*.txt' -newer "$1" 2> /dev/null | head -n 1 || true
}

# Prints a crash report's description and the error below it on one line; the description alone ("Bootstrap" for a
# mod loading error) does not say what failed
# $1 crash report
crashSummary() {
    awk '/^Description: / { description = substr($0, 14); next }
         description != "" && !inError && NF { inError = 1 }
         inError && !NF { exit }
         inError { sub(/^[ \t]*(- )?/, ""); error = error (error == "" ? "" : " ") $0 }
         END { print description ": " error }' "$1"
}

# Whether FML failed before the game started, as with a missing dependency: it logs this line, then the loading
# errors, and writes no crash report
# $1 client log
hasStartFailed() {
    grep -qF 'Failed to start FML' "$1"
}

# Prints the loading errors FML logged when it failed to start, joined by "; "
# $1 client log
startErrors() {
    grep -A 20 -F 'Failed to start FML' "$1" | grep $'^\t- ' | sed $'s/^\t- //' | paste -sd ';' - | sed 's/;/; /g' || true
}

# Prints the client's log lines of one step, from its start to the next step's
# $1 client log, $2 step
stepLog() {
    awk -v start="Scoreline client check: $2 started" '
        /Scoreline client check: [a-z-]+ started/ { inStep = index($0, start) > 0 }
        inStep { print }' "$1"
}

# Checks one step's log lines and collects its screenshots
# $1 step, $2 client log
checkStep() {
    local step=$1 log=$2 lines=$out/$1-client.log
    stepLog "$log" "$step" > "$lines"
    if [ ! -s "$lines" ]; then
        fail "$step: the client ended before this step"
        return
    fi
    if grep -qF "Scoreline client check: $step failed" "$lines"; then
        # The step's own reason explains the missing screenshots and responses
        fail "$step: $(grep -F "Scoreline client check: $step failed" "$lines" | head -n 1 | sed 's/.*failed: //')"
        return
    elif ! grep -qF "Scoreline client check: $step ok" "$lines"; then
        fail "$step: the client ended without finishing the step, see $lines"
    fi
    if [ "$step" = settings ]; then
        # The settings screen, not the list: no request expected; one screenshot per tab, the stat picker, then three
        # of the made-up list
        local shots=("$screenshots"/settings-*.png)
        if [ -f "${shots[0]}" ]; then
            cp -- "${shots[@]}" "$out/"
        fi
        if [ ! -f "$screenshots/settings-6.png" ]; then
            fail "$step: fewer than six screenshots; the General and the Server tab, the stat picker and three of the made-up list are expected"
        fi
        return
    fi
    if [ "$step" = vanilla ]; then
        if grep -qF 'Client sent: stats_request' "$lines"; then
            fail "$step: the client sent a stats_request to a vanilla server"
        fi
    elif ! grep -qF 'Client received: stats_response' "$lines"; then
        fail "$step: the client received no stats_response"
    fi
    if [ -f "$screenshots/$step.png" ]; then
        cp -- "$screenshots/$step.png" "$out/"
    else
        fail "$step: no screenshot"
    fi
    if [ "$step" = modded ]; then
        if [ -f "$screenshots/$step-picker.png" ]; then
            cp -- "$screenshots/$step-picker.png" "$out/"
        else
            fail "$step: no screenshot of the stat picker"
        fi
    fi
    if [ "$step" = modded-many ]; then
        if [ -f "$screenshots/$step-narrow.png" ]; then
            cp -- "$screenshots/$step-narrow.png" "$out/"
        else
            fail "$step: no screenshot in the narrow window"
        fi
    fi
}

# Runs the client through all steps and checks its log and screenshots
runClient() {
    local log=$out/client.log
    # Crash reports newer than this file are this run's own. Not the log: the client writes to it all the time
    local started=$out/client.started
    echo "Client check: the client"
    touch -- "$started"
    timeout "$clientSeconds" "${display[@]}" ./gradlew --console=plain :neoforge:runClientCheck > "$log" 2>&1 &
    local clientPid=$! hasStarted=false crash=
    # Until the client ends. A mod loading error opens FML's error window, which waits for a click, so a failed FML
    # start or a new crash report ends the client at once. A game that cannot open its window hangs instead of
    # exiting: the start limit gives up on it.
    for ((waited = 0; ; waited++)); do
        kill -0 "$clientPid" 2> /dev/null || break
        crash=$(newCrashReport "$started")
        if [ -n "$crash" ] || hasStartFailed "$log"; then
            # The game may still be writing the report or the errors
            sleep 1
            endClient "$clientPid"
            break
        fi
        if ! $hasStarted; then
            if grep -qF 'Scoreline client check: client started' "$log"; then
                hasStarted=true
            elif ((waited >= startSeconds)); then
                fail "the client did not start the check within $startSeconds s; its window or graphics may have failed, see $log"
                endClient "$clientPid"
                break
            fi
        fi
        sleep 1
    done
    local status=0
    wait "$clientPid" || status=$?
    # A crash that ended the game by itself, after the check had started
    [ -n "$crash" ] || crash=$(newCrashReport "$started")
    rm -f -- "$started"

    # Other mods' load warnings do not fail the check, since Scoreline cannot fix them, but the result names them
    while IFS= read -r warning; do
        otherModWarnings+=("$warning")
    done < <(grep -F "Scoreline client check: other mod's load warning:" "$log" | sed 's/.*client check: //')

    # A failed start explains everything else the check missed
    if hasStartFailed "$log"; then
        fail "FML did not start: $(startErrors "$log"), see $log"
        return
    fi
    if [ -n "$crash" ]; then
        cp -- "$crash" "$out/crash-report.txt"
        fail "the game crashed: $(crashSummary "$crash"), see $out/crash-report.txt"
    fi
    grep -qF "Scoreline $version loaded" "$log" || fail "Scoreline $version did not load in the client"
    if grep -qF 'Scoreline client check: start failed' "$log"; then
        fail "start: $(grep -F 'Scoreline client check: start failed' "$log" | head -n 1 | sed 's/.*start failed: //')"
    fi
    for step in "${steps[@]}"; do
        checkStep "$step" "$log"
    done
    if ! grep -qF 'Scoreline client check: done' "$log"; then
        fail "the client ended before the check was done (exit code $status), see $log"
    fi
}

rm -rf -- "$out"
mkdir -p "$out" "$screenshots" "$crashReports"
rm -f -- "$screenshots"/*.png

# On Linux without a display, the client runs on a virtual screen, and Mesa's software renderer (llvmpipe) draws
# OpenGL without a graphics card. Minecraft opens its window with SDL 3, whose GLX visual search finds none that fits on
# Xvfb, so SDL is told to use EGL; Mesa's software Vulkan (lavapipe) is Minecraft's fallback. glxinfo's full output,
# with the visuals, goes into the results, so a missing driver or visual shows at once.
display=()
if [ "$(uname -s)" = Linux ] && [ -z "${DISPLAY:-}" ]; then
    display=(xvfb-run -a -s '-screen 0 1280x800x24 +extension GLX +render -noreset' env LIBGL_ALWAYS_SOFTWARE=1 SDL_VIDEO_FORCE_EGL=1)
    if command -v glxinfo > /dev/null; then
        "${display[@]}" glxinfo > "$out/glxinfo.txt" 2>&1 || true
    fi
fi

# 1. Compile once, so the server and the client started next do not build at the same time
./gradlew --console=plain :neoforge:classes :neoforge:gametestClasses :neoforge:clientcheckClasses > "$out/build.log" 2>&1 ||
    abort "the build failed, see $out/build.log"
# The version that was built, as the mod reports it: a development build adds the commit to the one in gradle.properties
version=$(tr -d '\r' < neoforge/build/resources/main/META-INF/neoforge.mods.toml | sed -n 's/^version = "\(.*\)"$/\1/p')

# 2. The vanilla server of this Minecraft version, once
if [ ! -f "$vanillaDir/server.jar" ]; then
    mkdir -p "$vanillaDir"
    manifest=$(curl -fsSL https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) ||
        abort "could not download Mojang's version manifest"
    versionUrl=$(echo "$manifest" | grep -o "{\"id\": *\"$minecraft\"[^}]*}" | grep -o '"url": *"[^"]*"' | grep -o 'https://[^"]*') ||
        abort "Mojang's version manifest has no version $minecraft"
    server=$(curl -fsSL "$versionUrl" | tr -d '\n' | grep -o '"server": *{[^}]*}') ||
        abort "version $minecraft has no server download"
    serverUrl=$(echo "$server" | grep -o 'https://[^"]*')
    serverSha1=$(echo "$server" | grep -o '"sha1": *"[^"]*"' | grep -o '[0-9a-f]\{40\}')
    curl -fsSL -o "$vanillaDir/server.jar.part" "$serverUrl" || abort "could not download the vanilla server"
    echo "$serverSha1  $vanillaDir/server.jar.part" | sha1sum -c --quiet - || abort "the vanilla server's checksum does not match"
    mv -- "$vanillaDir/server.jar.part" "$vanillaDir/server.jar"
fi

# 3. Both servers, each with a fresh world; they start at the same time
# Writes a server's files: the EULA and its settings. Offline and without a white-list (on by default since 26.3), as for
# the dev server, since the dev client has no account. Peaceful: slimes spawn on flat land, and a killed player would get
# the death screen in place of the list.
# $1 server folder, $2 port
prepareServer() {
    mkdir -p "$1"
    rm -rf -- "$1/world" "$1/logs"
    echo "eula=true" > "$1/eula.txt"
    cat > "$1/server.properties" << EOF
online-mode=false
white-list=false
server-port=$2
level-type=minecraft\:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
generate-structures=false
spawn-protection=0
difficulty=peaceful
max-players=100
EOF
}
prepareServer "$vanillaDir" "$vanillaPort"
prepareServer "$moddedDir" "$moddedPort"

echo "Client check: the servers"
# One value per modded step: the server moves on to the next each time the client leaves, and stops after the last
./gradlew --console=plain :neoforge:runScreenshotServer -PmockPlayers=1,4,45 -PmockObjective=false,true,false \
    -PmockSpectators=0,1,0 > "$out/modded-server.log" 2>&1 &
moddedPid=$!
# A coprocess, so the script can type "stop" into the server's console
vanillaLog=$PWD/$out/vanilla-server.log
# The server of 26.x needs Java 25; JAVA_HOME wins over an older java on the PATH
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
coproc VANILLA { cd "$vanillaDir" && exec "$java" -Xmx1G -jar server.jar nogui > "$vanillaLog" 2>&1; }
vanillaPid=$VANILLA_PID
waitFor "$out/vanilla-server.log" 'Done (' "$vanillaPid" ||
    fail "the vanilla server did not start, see $out/vanilla-server.log"
waitFor "$out/modded-server.log" '1 mock players joined' "$moddedPid" ||
    fail "the screenshot server did not start with its mock player, see $out/modded-server.log"

# 4. The client, through all steps. The settings and the world of an earlier run would show instead of these. Six
# columns of every kind: general stats, one of them a mod's, a block's and a mob's. ClientCheck finds column 3 by its
# name
rm -rf -- neoforge/runs/clientcheck/saves/scoreline-check
rm -f -- neoforge/runs/clientcheck/config/scoreline-*.json
mkdir -p neoforge/runs/clientcheck/config
cat > neoforge/runs/clientcheck/config/scoreline-client.json << 'EOF'
{
  "statColumns": [
    "minecraft.custom:minecraft.play_time",
    "minecraft.custom:minecraft.deaths",
    "minecraft.custom:minecraft.walk_one_cm",
    "examplemod:balance",
    "minecraft.mined:minecraft.diamond_ore",
    "minecraft.killed:minecraft.zombie"
  ]
}
EOF
runClient

# 5. Stop the servers: the modded one stops itself when the client has left it for the last time. Both get a little time
# The braces send the error of a server that already ended to /dev/null, not the server's console
{ echo stop >&"${VANILLA[1]}"; } 2> /dev/null || true
for ((waited = 0; waited < 60; waited++)); do
    kill -0 "$vanillaPid" 2> /dev/null || kill -0 "$moddedPid" 2> /dev/null || break
    sleep 1
done
kill "$vanillaPid" "$moddedPid" 2> /dev/null || true
pkill -f -- ':neoforge:runScreenshotServer' 2> /dev/null || true
wait "$vanillaPid" 2> /dev/null || true
wait "$moddedPid" 2> /dev/null || true

# 6. The verdict
if [ ${#otherModWarnings[@]} -gt 0 ]; then
    echo "Other mods' load warnings (not Scoreline's, so they do not fail the check):"
    printf '  %s\n' "${otherModWarnings[@]}" | sort -u
fi
if [ ${#failures[@]} -gt 0 ]; then
    echo "Client check failed (${#failures[@]}):"
    printf '  %s\n' "${failures[@]}"
    exit 1
fi
echo "Client check passed: the screenshots are in $out; look at them"
