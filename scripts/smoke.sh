#!/usr/bin/env bash
# Smoke test: a dedicated NeoForge server starts with the built jars and stops cleanly, twice: with Scoreline and Example
# Mod, whose stats Scoreline must find, and with Example Mod alone, which must also load where Scoreline is missing.
# Run ./gradlew build first. The server is installed once per NeoForge version into build/smoke-server; each run
# starts from an empty world, mods and logs folder, so console.log there is that of the last run.
# SMOKE_START_SECONDS (default 300) bounds the start, SMOKE_STOP_SECONDS (default 60) the stop.
set -euo pipefail

# Go to the project root
cd "$(dirname "$0")/.."

neoforge=$(grep '^neoforge_version=' gradle.properties | cut -d= -f2)
server=build/smoke-server
console=$server/console.log
startSeconds=${SMOKE_START_SECONDS:-300}
stopSeconds=${SMOKE_STOP_SECONDS:-60}

# Prints why the test failed and the end of the server's console, then exits 1
fail() {
    echo "Smoke test failed: $1"
    if [ -f "$console" ]; then
        echo "--- last lines of $console"
        tail -n 40 "$console"
    fi
    exit 1
}

# 1. Install the dedicated server of this NeoForge version once
if [ ! -f "$server/.installed-$neoforge" ]; then
    rm -rf -- "$server"
    mkdir -p "$server"
    installer=neoforge-$neoforge-installer.jar
    curl -fsSL -o "$server/$installer" "https://maven.neoforged.net/releases/net/neoforged/neoforge/$neoforge/$installer" ||
        fail "could not download the NeoForge installer $neoforge"
    (cd "$server" && java -jar "$installer" --installServer .) > "$server/install.log" 2>&1 ||
        fail "the NeoForge installer failed, see $server/install.log"
    touch "$server/.installed-$neoforge"
fi

# The installer writes the server's arguments into files; the Windows one uses ';' in the class path
case "$(uname -s)" in
    MINGW* | MSYS* | CYGWIN*) argsFile=win_args.txt ;;
    *) argsFile=unix_args.txt ;;
esac

# 2. The built jars
# Prints the version that was built, as the mod reports it; older jars may lie next to the new one.
# $1: the mod's module
built_version() {
    tr -d '\r' < "$1/build/resources/main/META-INF/neoforge.mods.toml" | sed -n 's/^version = "\(.*\)"$/\1/p'
}
for module in neoforge example-mod; do
    [ -f "$module/build/resources/main/META-INF/neoforge.mods.toml" ] || fail "no built mod in $module/build; run ./gradlew build first"
done
# Not the version in gradle.properties: a development build adds the commit to it
version=$(built_version neoforge)
scoreline=$(find neoforge/build/libs -maxdepth 1 -name "scoreline-$version+*-neoforge.jar" | head -n 1)
[ -n "$scoreline" ] || fail "no built jar for version $version in neoforge/build/libs; run ./gradlew build first"
exampleVersion=$(built_version example-mod)
exampleMod=example-mod/build/libs/example-mod-$exampleVersion.jar
[ -f "$exampleMod" ] || fail "$exampleMod is missing; run ./gradlew build first, and check that example-mod/build.gradle has the version of its neoforge.mods.toml"

# Starts a server with only the given mods in a fresh world, stops it once it is ready, and fails unless both went well
# and its log fits. Before the call, the array "expected" holds the texts the log must have, and "forbidden" a regular
# expression that no line of it may match, or nothing.
# $1: what is installed, for the messages; the rest: the mods' jars
run_server() {
    local installed=$1
    shift
    rm -rf -- "$server/mods" "$server/world" "$server/logs" "$console"
    mkdir -p "$server/mods"
    cp -- "$@" "$server/mods/"
    echo "eula=true" > "$server/eula.txt"
    cat > "$server/server.properties" << 'EOF'
online-mode=false
server-port=25599
level-type=minecraft\:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
generate-structures=false
spawn-protection=0
max-players=1
EOF

    # A coprocess, so this script can write to the server's console and watch its log. The whole run is bounded, so a
    # server that hangs on start or stop fails the test instead of the job's time limit.
    coproc SERVER { cd "$server" && exec timeout "$((startSeconds + stopSeconds))" java @user_jvm_args.txt "@libraries/net/neoforged/neoforge/$neoforge/$argsFile" nogui > console.log 2>&1; }
    local serverPid=$SERVER_PID
    local outcome=timeout
    local waited
    for ((waited = 0; waited < startSeconds; waited++)); do
        if grep -q 'Done (' "$console" 2> /dev/null; then
            outcome=ready
            break
        fi
        # A mod that fails to load leaves the server running without starting it: end it at once
        if grep -q -e 'Failed to start the minecraft server' -e 'ModLoadingException' "$console" 2> /dev/null; then
            outcome=failed
            break
        fi
        kill -0 "$serverPid" 2> /dev/null || {
            outcome=exited
            break
        }
        sleep 1
    done
    if [ "$outcome" = ready ]; then
        echo stop >&"${SERVER[1]}"
    elif kill -0 "$serverPid" 2> /dev/null; then
        kill "$serverPid" 2> /dev/null || true
    fi
    local status=0
    wait "$serverPid" || status=$?

    case "$outcome" in
        failed) fail "the server with $installed failed to start" ;;
        exited) fail "the server with $installed exited before it was ready" ;;
        timeout) fail "the server with $installed was not ready within $startSeconds s" ;;
    esac
    local text
    for text in "${expected[@]}"; do
        grep -qF -- "$text" "$console" || fail "the log of the server with $installed does not say '$text'"
    done
    if [ -n "$forbidden" ] && grep -E -- "$forbidden" "$console"; then
        fail "the log of the server with $installed has the lines above, which it must not have"
    fi
    [ "$status" -eq 0 ] || fail "the server with $installed did not stop cleanly (exit code $status)"
    echo "Smoke test passed: a dedicated NeoForge $neoforge server with $installed started and stopped cleanly"
}

# 3. Both mods: each works as a jar, and Scoreline finds Example Mod's stats
expected=("Scoreline $version loaded" "16 API stat definitions from examplemod")
forbidden=""
run_server "Scoreline $version and Example Mod" "$scoreline" "$exampleMod"

# 4. Example Mod alone: its registration for Scoreline's API must not break a server without Scoreline. Without it no line
# has a reason to name one of Scoreline's classes, so one that does is an error about a missing class. Not just "scoreline",
# which is also in the path of this folder.
expected=("examplemod")
forbidden='foursource[./]scoreline'
run_server "Example Mod only" "$exampleMod"
