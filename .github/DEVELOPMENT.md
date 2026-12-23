# Developing Scoreline

How to set up the project, where things are, and what every command does. How to contribute is explained in [CONTRIBUTING.md](CONTRIBUTING.md).

- [Setup](#setup)
- [Everyday commands](#everyday-commands)
- [Modules](#modules)
- [Code rules](#code-rules)
- [Checks on a pull request](#checks-on-a-pull-request)
- [All Gradle tasks](#all-gradle-tasks)
- [All scripts](#all-scripts)

## Setup

You need Git and a JDK 25. Gradle comes with the project: run it as `./gradlew`, or `gradlew.bat` in the Windows command prompt and PowerShell. The first build downloads and decompiles Minecraft, which can take ten minutes or more.

The scripts in `scripts/` need Bash, also on Windows, where Git Bash works, for example.

## Everyday commands

| Command | What it does |
| --- | --- |
| `./gradlew :neoforge:runClient` | Starts Minecraft with the mod |
| `./gradlew :neoforge:runMockServer` | Starts a server with 45 mock players; join it at `localhost:25603`. Best for looking at the TAB list |
| `./gradlew :common:test` | Runs the unit tests |
| `./gradlew spotlessApply` | Formats the code |
| `./gradlew build` | Compiles, tests and checks everything, and packages the mod into `neoforge/build/libs/` |

## Modules

| Module | Holds |
| --- | --- |
| `common` | Almost all code. It uses only Minecraft's own classes, nothing of a mod loader |
| `neoforge` | Connects `common` to the NeoForge mod loader: registers events, keys and network messages. It also holds the game tests |
| `api` | The classes other mods use to add their own stats. Published on Maven Central. Its unit tests are in `common` |
| `example-mod` | A small second mod that adds stats through `api`: an example for mod developers, and what the game tests check the API with. Never part of Scoreline |
| `tools` | Development tools, such as the performance comparison. Never part of the mod |
| `build-logic` | Build settings that the modules share |

`common` and `api` are not libraries that `neoforge` depends on: their source files are compiled again as part of `neoforge`, so the mod is a single jar.

Other folders: `docs` is the [documentation site](https://4source.github.io/scoreline-minecraft-mod/), `design` the design document and my plans, `store` the texts of the store pages.

## Code rules

**Structure**

- Loader modules only register things. Logic goes into `common`.
- Code that decides what to draw is kept apart from the code that draws, so it can be tested without a running game.
- Logic gets what it needs as parameters: the time, the players, the network. It never calls `Minecraft.getInstance()`, `Services` or the system clock itself.

**Style**

- `./gradlew spotlessApply` does the formatting. The profile is `config/eclipse-formatter.xml`, which VS Code and Eclipse can use directly.
- Names follow the [Google Java Style Guide](https://google.github.io/styleguide/javaguide.html#s5-naming): no `I` before an interface's name, no `Helper`, `Manager` or `Util` at the end of a class's. A boolean reads as a question (`isShown`), and a name says its unit (`delayMillis`).
- Every method, constructor, field and constant has Javadoc, private ones too. For a method, that is a description, each `@param` and the `@return`. Tests and benchmarks are the exception.

**API**

- The Javadoc in `api` is also the API reference on the docs site. A new class there needs an entry under "API reference" in `mkdocs.yml`, or the docs build fails.
- Until v1.0 the API may still change, but every change can break other mods. Name it in the pull request.

**Tests**

- A unit test's name says what must hold, for example `admitsKnownStats`. A comment above it names the bug the test catches.
- Many tests start with a number, such as `t34_admitsKnownStats`. It refers to a table in one of my plans. Leave it out.
- At least 95 % of the lines and 90 % of the branches must be covered, in total and in each class. Only code that cannot run without the game is left out; it is listed with a reason in `common/build.gradle`.
- `tools` needs 100 % of both.
- If you need help with a test, or don't know how to test something, mention it in the pull request, and I add it.

**Benchmarks**

Code that runs every tick, every frame or for every network message needs a benchmark. If `BenchmarkRuleTest` reports that one is missing, you don't have to write it: mention it in the pull request, and I add it.

**Texts**

Every text a player sees is in `en_us.json`. Other languages can follow later.

## Checks on a pull request

| Check | What it does | If it fails |
| --- | --- | --- |
| `build` | Builds the mod and the docs, runs all tests, the code style check and the game tests | Run `./gradlew build`. For the code style, `./gradlew spotlessApply` fixes it |
| `performance` | Compares how much memory the benchmarks use before and after the change | The table in the job's summary shows which one got worse. If that is the price of the feature, say so in the pull request |
| `mutation` | Changes the code in small ways and expects a test to fail each time | The report `mutation-reports` shows the changes no test noticed. Add a test for them |
| `fuzzing` | Feeds random bytes to the code that reads network messages | The report `fuzzing-findings` has the input that broke it. Fix the code and add the file to the saved inputs |
| `client-check` | Starts a real client and takes screenshots | Look at the log and the screenshots in `client-check` |

The last three only do something if the pull request changes code they are about; otherwise they pass at once. The slowest checks run every night on `master` and before a release.

## All Gradle tasks

`./gradlew tasks` lists every task, also Gradle's own.

### Run the game

| Task | What it does | Options |
| --- | --- | --- |
| `:neoforge:runClient` | Starts Minecraft with the mod | `-Pusername=<name>` plays as another player, with a game folder of its own, so two clients can run at once |
| `:neoforge:runServer` | Starts a dedicated server. As in every server run here, NeoForge accepts Minecraft's [EULA](https://aka.ms/MinecraftEULA) by itself | |
| `:neoforge:runMockServer` | Starts a server with mock players on port 25603, in a new world each time. Type `stop` to end it | `-PmockPlayers=<n>`: how many, 45 by default and at most<br>`-PmockObjective=true`: shows a scoreboard objective in the list<br>`-PmockSpectators=<n>`: how many of them are spectators |
| `:neoforge:runGameTestServer` | Runs the game tests on a server without a window and exits. Writes a coverage report to `neoforge/build/reports/jacoco/gameTestCoverageReport/` | |
| `:neoforge:runProfileServer` | Lets 50 mock players ask for statistics for 30 seconds and prints how long Scoreline's methods took. The recording is `neoforge/build/perf/profile.jfr` | |
| `:neoforge:runData` | Runs Minecraft's data generators | |
| `:neoforge:runScreenshotServer`, `:neoforge:runClientCheck` | Parts of `scripts/client-check.sh`, which starts them | |

The game tests, the mock server and the server of `scripts/client-check.sh` also load Example Mod; the other runs don't. `-PexampleMod` loads it in whichever run you start, `-PexampleMod=false` leaves it out. The game tests of the API fail without it.

The runs also load the profiler [spark](https://spark.lucko.me/) from CurseForge. Add `-Pspark_curseforge_file_id=` (with nothing after the `=`) to leave it out, for example if CurseForge cannot be reached.

### Test and check

| Task | What it does | Options |
| --- | --- | --- |
| `build` | `check` for all modules, and the jars | `-Prelease` gives the jar the version from `gradle.properties`; without it, the version is that of a development build |
| `check` | All tests and checks below, down to `checkJar` | |
| `:common:test`, `:tools:test` | Unit tests | `--tests '*RequestBudgetTest'` runs one class; add `.methodName` for one test |
| `:common:jacocoTestCoverageVerification`, `:tools:jacocoTestCoverageVerification` | Checks the test coverage | |
| `:common:jmhTest` | Runs every benchmark once, to see that it works, and checks that no benchmark is missing | |
| `:common:checkTranslations` | Lists the texts each language lacks. Missing texts are only a warning | |
| `spotlessCheck` | Checks the code style | |
| `:neoforge:checkJar` | Checks the contents of the built mod | |
| `spotlessApply` | Formats the code | |
| `:common:pitest`, `:tools:pitest` | Mutation testing. Not part of `check` | |
| `:common:jmh` | Measures all benchmarks, which takes a few minutes. The results are in `common/build/results/jmh/results.json` | |

To fuzz the code that reads network messages, set the environment variable `JAZZER_FUZZ=1` and run one fuzz test, for example in Bash:

```bash
JAZZER_FUZZ=1 ./gradlew :common:test --tests '*StatsRequestPayloadFuzzTest'
```

It runs for two minutes. Without the variable, the fuzz tests only try the saved inputs again.

### Generate files

| Task | When to run it |
| --- | --- |
| `:tools:generateConfigReference` | After changing a setting or its English text: updates the two configuration pages in `docs/` |
| `:api:docsJavadoc` | Before you build the docs site, and after changing the Javadoc in `api`: writes the API reference into `docs/developers/api/`, which is not in Git |
| `:tools:exportLogo` | After changing a logo in `docs/assets/`: updates the PNG files |
| `:common:generateGoldens` | Use `scripts/generate-goldens.sh` instead, which runs it |

### Publish the API

| Task | What it does |
| --- | --- |
| `:api:publishToMavenLocal` | Copies the API jar into the local Maven repository (`~/.m2/repository`), so another project on your computer can use it. Uploads nothing |
| `:api:publishToMavenCentral`, `:api:publishAndReleaseToMavenCentral` | Upload the API jar to Maven Central. Only the release workflow and I can, as they need my keys. The first waits for a click on the website, the second publishes at once |

### For the workflows

The workflows and scripts use these; you rarely need them by hand. Those of `tools` take their arguments with `--args='…'`, which the comments in `tools/build.gradle` describe.

| Task | What it does |
| --- | --- |
| `downloadDependencies` | Downloads everything any task needs, for the workflows' cache |
| `:tools:comparePerformance` | Compares two sets of benchmark results; `scripts/compare-performance.sh` runs it |
| `:tools:performanceHistory` | Maintains the data of the docs' performance page |
| `:tools:updateJson` | Adds a release to the file that NeoForge's update check reads |
| `:tools:docsVersions` | Decides which versions of the docs a release publishes |

### The docs site

It needs Python 3.11 or newer. The Gradle task writes the API reference, without which the build fails:

```bash
pip install -r docs/requirements.txt
./gradlew :api:docsJavadoc
mkdocs serve
```

The site is then at `http://127.0.0.1:8000`. `mkdocs build` checks it for broken links. The tests of its scripts run with `node --test "docs-tests/**/*.test.mjs"`.

## All scripts

Run them from any folder of the project, in Bash.

### For development

| Script | What it does | Options |
| --- | --- | --- |
| `scripts/smoke.sh` | Starts a real server with the built mods and stops it again, twice: with Scoreline and Example Mod, and with Example Mod alone. Run `./gradlew build` first | `SMOKE_START_SECONDS` (300) and `SMOKE_STOP_SECONDS` (60) limit how long each start and stop may take |
| `scripts/client-check.sh` | Starts a real client, joins a server without and one with Scoreline and Example Mod, and takes screenshots into `build/client-check/`. It downloads Minecraft's server and accepts its [EULA](https://aka.ms/MinecraftEULA) | `CLIENT_CHECK_START_SECONDS` (300) and `CLIENT_CHECK_CLIENT_SECONDS` (1800) limit how long a server's start and the whole client run may take |
| `scripts/generate-goldens.sh` | Writes the example network messages the tests compare with. Needed after a change to the network protocol. It asks before it overwrites one, and refuses to change those of a released version | |
| `scripts/compare-performance.sh <ref>` | Compares the benchmarks of your code with those of `<ref>`, a tag, branch or commit. The table is in `build/perf/comparison.md` | See below |
| `scripts/accept-regression.sh '<metric>' '<reason>'` | Accepts that a benchmark got worse on purpose, by adding it to `perf-accepted.txt`. `<metric>` is the name from the comparison's table, such as `ProtocolBenchmark.encodeHello (time)` | |

The names in capitals are environment variables, with their default in brackets.

Options of `compare-performance.sh`:

| Option | What it does |
| --- | --- |
| `--allocation-only` | Compares only the memory use, as on a pull request. Much faster than the full comparison |
| `--accepted <file>` | Doesn't fail for the regressions listed in the file, usually `perf-accepted.txt` |
| `--round <n>` | Measures only round `<n>` and compares nothing, so rounds can run on several machines |
| `--compare-only` | Measures nothing and compares the rounds already in `build/perf/`. Takes no `<ref>` |
| `ROUNDS=<n>` | Environment variable: how many rounds to measure, 5 by default, 1 with `--allocation-only` |
| `PERF_STALL_SECONDS=<n>` | Environment variable: stops a benchmark that prints nothing for this long, 300 by default |
| `ALLOW_NO_BASELINE=1` | Environment variable: accepts a `<ref>` that has no benchmarks yet |

### For releases

The release workflows run these.

| Script | What it does |
| --- | --- |
| `scripts/next-version.sh <patch\|minor\|major>` | Prints the next version, and fails if it already exists |
| `scripts/check-version.sh <version>` | Fails if `gradle.properties` has another version |
| `scripts/version-type.sh <version>` | Prints whether a version is published as alpha, beta or release |
