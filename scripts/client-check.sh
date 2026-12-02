#!/usr/bin/env bash
# Client startup check: starts a real client four times and takes a screenshot of the TAB list each time.
#   vanilla      joins a vanilla server: the list without stat columns, and no stats_request sent
#   modded       joins a server with Scoreline and 1 mock player: the list with stat columns
#   modded-objective  joins a server with Scoreline, 4 mock players, a number objective "Kills" and 1 spectator
#   modded-many  joins a server with Scoreline and 45 mock players: 19 players, "+26 more", a scrolling header
# The screenshots and the logs land in build/client-check/; a person looks at the screenshots. The check fails when
# a step logs "failed" or never logs "ok", when the client did not log "Scoreline <version> loaded", when the
# vanilla step sent a stats_request, or when a modded step received no stats_response.
# The vanilla server jar is downloaded once from Mojang into build/client-check-server/<version>; starting it accepts
# its EULA. On Linux without a display the client runs under xvfb-run (packages xvfb and mesa-utils).
# CLIENT_CHECK_START_SECONDS (default 300) bounds a server's start, CLIENT_CHECK_CLIENT_SECONDS (default 900) a client.
set -euo pipefail

# Go to the project root
cd "$(dirname "$0")/.."

version=$(grep '^version=' gradle.properties | cut -d= -f2)
minecraft=$(grep '^minecraft_version=' gradle.properties | cut -d= -f2)
out=build/client-check
vanillaDir=build/client-check-server/$minecraft
moddedDir=neoforge/runs/screenshot-server
screenshots=neoforge/runs/clientcheck/screenshots
startSeconds=${CLIENT_CHECK_START_SECONDS:-300}
clientSeconds=${CLIENT_CHECK_CLIENT_SECONDS:-900}
vanillaPort=25601
moddedPort=25602
failures=()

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

# Runs the client for one step and checks its log and screenshot
# $1 step, $2 port
runClient() {
    local step=$1 port=$2 log=$out/$1-client.log
    echo "Client check: $step"
    timeout "$clientSeconds" "${display[@]}" ./gradlew --console=plain :neoforge:runClientCheck \
        "-PclientCheckStep=$step" "-PclientCheckServer=localhost:$port" > "$log" 2>&1 &
    local clientPid=$!
    # A game that cannot open its window hangs instead of exiting: give up when the check has not started in time
    if ! waitFor "$log" "Scoreline client check: $step started" "$clientPid"; then
        fail "$step: the client did not start the check within $startSeconds s; its window or graphics may have failed, see $log"
        kill "$clientPid" 2> /dev/null || true
        # timeout passes the signal on, but xvfb-run does not, so the game's Gradle run is ended by its arguments too
        pkill -f -- "-PclientCheckStep=$step" 2> /dev/null || true
    fi
    local status=0
    wait "$clientPid" || status=$?

    grep -qF "Scoreline $version loaded" "$log" || fail "$step: Scoreline $version did not load in the client"
    if grep -qF "Scoreline client check: $step failed" "$log"; then
        fail "$step: $(grep -F "Scoreline client check: $step failed" "$log" | head -n 1 | sed 's/.*failed: //')"
    elif ! grep -qF "Scoreline client check: $step ok" "$log"; then
        fail "$step: the client ended without finishing the step (exit code $status), see $log"
    fi
    if [ "$step" = vanilla ]; then
        if grep -qF 'Client sent: stats_request' "$log"; then
            fail "$step: the client sent a stats_request to a vanilla server"
        fi
    elif ! grep -qF 'Client received: stats_response' "$log"; then
        fail "$step: the client received no stats_response"
    fi
    if [ -f "$screenshots/$step.png" ]; then
        cp -- "$screenshots/$step.png" "$out/"
    else
        fail "$step: no screenshot"
    fi
}

# Runs one modded step against the screenshot server with a number of mock players
# $1 step, $2 mock players, $3 whether to show a number objective (true/false), $4 spectators among the mock players
runModded() {
    local step=$1 players=$2 objective=${3:-false} spectators=${4:-0} log=$out/$1-server.log
    mkdir -p "$moddedDir"
    echo "eula=true" > "$moddedDir/eula.txt"
    # Offline and without a white-list (on by default since 26.3), as for the dev server, since the dev client has no
    # account; room for the mock players, which count against max-players
    # A world of its own per step: a server that was ended late cannot write into the next step's world
    cat > "$moddedDir/server.properties" << EOF
online-mode=false
white-list=false
level-name=world-$step
server-port=$moddedPort
level-type=minecraft\:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
generate-structures=false
spawn-protection=0
max-players=100
EOF
    rm -rf -- "$moddedDir/world-$step"
    ./gradlew --console=plain :neoforge:runScreenshotServer "-PmockPlayers=$players" "-PmockObjective=$objective" \
        "-PmockSpectators=$spectators" > "$log" 2>&1 &
    local serverPid=$!
    if waitFor "$log" "$players mock players joined" "$serverPid"; then
        runClient "$step" "$moddedPort"
    else
        fail "$step: the screenshot server did not start with $players mock players, see $log"
    fi
    # The server stops itself when the client leaves; give it a little time, then end it
    for ((waited = 0; waited < 60; waited++)); do
        kill -0 "$serverPid" 2> /dev/null || break
        sleep 1
    done
    kill "$serverPid" 2> /dev/null || true
    pkill -f -- "-PmockPlayers=$players " 2> /dev/null || true
    wait "$serverPid" 2> /dev/null || true
}

rm -rf -- "$out"
mkdir -p "$out" "$screenshots"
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

# 3. vanilla: a fresh world on the vanilla server
rm -rf -- "$vanillaDir/world" "$vanillaDir/logs"
echo "eula=true" > "$vanillaDir/eula.txt"
# Offline and without a white-list (on by default since 26.3), as for the dev server
cat > "$vanillaDir/server.properties" << EOF
online-mode=false
white-list=false
server-port=$vanillaPort
level-type=minecraft\:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
generate-structures=false
spawn-protection=0
EOF
# A coprocess, so the script can type "stop" into the server's console
vanillaLog=$PWD/$out/vanilla-server.log
# The server of 26.x needs Java 25; JAVA_HOME wins over an older java on the PATH
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
coproc VANILLA { cd "$vanillaDir" && exec "$java" -jar server.jar nogui > "$vanillaLog" 2>&1; }
vanillaPid=$VANILLA_PID
if waitFor "$out/vanilla-server.log" 'Done (' "$vanillaPid"; then
    runClient vanilla "$vanillaPort"
else
    fail "vanilla: the vanilla server did not start, see $out/vanilla-server.log"
fi
# The braces send the error of a server that already ended to /dev/null, not the server's console
{ echo stop >&"${VANILLA[1]}"; } 2> /dev/null || true
for ((waited = 0; waited < 60; waited++)); do
    kill -0 "$vanillaPid" 2> /dev/null || break
    sleep 1
done
kill "$vanillaPid" 2> /dev/null || true
wait "$vanillaPid" 2> /dev/null || true

# 4. modded, modded-objective and modded-many: a fresh screenshot server each, so each screenshot starts clean
runModded modded 1
runModded modded-objective 4 true 1
runModded modded-many 45

# 5. The verdict
if [ ${#failures[@]} -gt 0 ]; then
    echo "Client check failed (${#failures[@]}):"
    printf '  %s\n' "${failures[@]}"
    exit 1
fi
echo "Client check passed: four screenshots in $out; look at them"
