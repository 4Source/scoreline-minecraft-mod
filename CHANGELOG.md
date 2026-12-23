# Changelog

## 0.6.0 - 2026-12-23

### Features

- **api:** Add the classes other mods define stats with
- **net:** Add the parts of hello version 3
- **server:** Describe API stats in any language
- **net:** Send the API stats in the hello
- **server:** Handle client language changes and hello updates
- **example-mod:** Add player quest tracking and stats
- **formatters:** Add DecimalsFormat for precise decimal representation
- **client:** Implement ApiStats and StatCatalog
- **stat-picker:** Enhance stat picker with mod names
- **tab-view:** Show TAB list to players alone with stat columns

### Fixes

- **settings:** Let a settings group fold during a search

### Other

- **docs:** Name each Pages build after the gh-pages commit
- **plan:** Add the performance page's implementation plan
- **perf:** Recognise a changed benchmark from its compiled code
- **perf:** Keep a comparison's medians in one small file
- **perf:** Build one history from runs on different machines
- **perf:** List the benchmarks that changed most for a release's summary
- **perf:** Add every release and nightly run to the benchmarks' history
- **perf:** Show every benchmark's history on the docs site
- Link the performance page in the navigation
- **plan:** Tick the history on gh-pages
- **perf:** Draw the charts into their own element, not into the heading
- **plan:** Tick the performance page's checks on GitHub
- Share one download cache and wait when Maven Central is busy
- Give development builds a version of their own
- **perf:** Show memory below 1 byte as 0 and its changes in percent
- **spec:** Decide v0.6: stats about items and mobs, names in the hello, Maven Central
- **plan:** Add v0.6 implementation plan
- **api:** Add the API module
- **server:** Look up every stat in one place
- **net:** Move PlayerStats to net/wire
- **gitattributes:** Mark golden files and fuzz inputs as binary
- **client:** Add UnitFormat for number with units
- **client:** Enhance stat text handling with fallbacks
- **api:** Publish the API jar to Maven Central
- **perf:** Accept the extra memory of a stats answer
- **docs:** Write the API reference from the Javadoc
- Add getting started guide and API usage info
- **server:** Write a stats answer's values into arrays
- **spec:** Show the TAB list to a player alone if it has stat columns
- **plan:** Add v0.6 TAB list alone implementation plan
- Add a contribution guide, a development guide and issue forms
## 0.5.0 - 2026-12-13

### Features

- **fuzzy-query:** Implement fuzzy search scoring and ranking
- **settings:** Add the settings screen's state, layout and docs links
- **settings:** Replace YACL's screen with Scoreline's own
- **stats:** Add unique stat list setting
- **tabview:** Show any stat as a column
- **tabview:** Implement mouse wheel scrolling for tab list
- **stat-picker:** Implement stat picker UI and functionality
- **settings:** Implement stat column picker functionality
- **release:** Publish v0.5 as beta and extend the client check

### Fixes

- **docs:** Open the changelog at a version anchor in dev too
- **client:** Write negative decimal times with their sign
- **docs:** Keep the changelog entry's heading below the sticky header

### Other

- **spec:** Publish the draft release after an approval of its own
- Publish the draft release after the maintainer's approval
- **spec:** Decide v0.5: six columns, a scroll bar and a column header style
- **plan:** Add v0.5 implementation plan
- **docs:** Keep a version's docs only from v1.0 on
- Give each setting's heading its key as id
- Remove YACL
- **client-check:** Photograph a settings list longer than the screen
- **tabview:** Update player entry structure and sorting
- **lang:** Check that language files match the code
- **neoforge:** Add a server with mock players to join by hand
- **client-check:** Run every step in one client
- Describe the stat picker, scrolling and the own settings screen
- **client:** Write decimal times without a StringBuilder
- **server:** Check stat IDs without a regular expression
- **perf:** Accept the allocation of six stat columns
- **store:** Keep the store listing in the repository
- **store:** Give the description fixed sections
- **spec:** Update the store listing with each release
- **plan:** Add Task 10, performance before the v0.5 release
- **tabview:** Keep the stat cells' texts between frames
- **server:** Look each stat up only once
- **tabview:** Draw the list in layers and clip only what is too wide
- **tabview:** Keep both icon caches in GuiCanvas
- **perf:** Accept only the rows that do more work
- **tabview:** Make the game's texts in a class of their own
- **perf:** Make the frame benchmark's texts as the game does
- **perf:** Accept the frame benchmark's real texts
- **plan:** Tick the comparison with v0.4.0
## 0.4.0 - 2026-12-06

### Features

- **settings:** Implement SettingList and SettingStore
- **client:** Add the time format setting and forget the old server at login
- **settings:** Implement settings screen with YACL support
- **docs:** Show the newest download page and changelog in every docs version

### Fixes

- **docs:** Update completion status

### Other

- **plan:** Add v0.3.1 implementation plan
- **perf:** Add the protocol's worst cases and benchmark IDs
- **perf:** Benchmark the server's largest request and a request flood
- **perf:** Benchmark the client's hidden and sending ticks and its largest response
- **client:** Move the TAB view under client/ui
- **client:** Update ScorelineClient to use fixed stat IDs
- **perf:** Drop an unused import and an unused field
- Let the test JVMs use Unsafe and native access without warnings
- Give the flat test worlds their layers
- Create the App token from the App's client ID
- **docs:** Publish the site from the Docs workflow
- **spec:** End the release workflow at the release pull request and publish on its merge
- **release:** Publish a release when its pull request is merged
- **spec:** Decide the v0.4 settings, time format, screen tabs, optional YACL and live server settings
- **plan:** Add v0.4 implementation plan
- **server:** Add comprehensive tests for server settings
- **readme:** Update README for clarity and structure
- **docs:** Generate the configuration reference from the setting definitions
- **clientcheck:** Photograph each tab of the settings screen and fail on Scoreline's load issues
- **release:** Check that YACL stays optional and unpacked, and name it on CurseForge
- **docs:** Merge a release's unchanged docs into the newest version
- Explain the client and server settings and give the site its v0.4 structure
- **spec:** Publish as beta from v0.5, so CurseForge search lists the mod
- **spec:** Let operators change server settings in v0.8, with a permission per setting
- **spec:** Run the rounds of the nightly and release performance comparison as parallel jobs
- **performance:** Run the rounds of the nightly and release comparison as parallel jobs
## 0.3.0 - 2026-12-02

### Features

- **platform:** Implement Platform interface and NeoForge support
- **client:** Implement StatColumn and StatValueFormat
- **client:** Implement ClientStats and ScorelineClient updates
- **tabview:** Add ListedPlayer and VanillaTabListOrder
- **tabview:** Implement TabListLayout and related classes
- **tabview:** Add HealthBlink and TextScroll classes
- **client:** Enhance client directory handling and server properties
- **tabview:** Implement custom TAB view with mixins
- **tabview:** Implement HeartsLayout and ListSprite classes
- **tabview:** Add new classes for TAB list functionality
- **tabview:** Implement TabListColors and TabListPainter
- **tabview:** Implement TabListReader for TAB list management
- **tabview:** Add objective header support in tab list
- **logo:** Add the Scoreline logo as mod list icon and banner
- **release:** Announce new versions through NeoForge's update check

### Other

- **plan:** Add v0.2.1 implementation plan
- Rename payload test helpers and lower-case RequestBudgetTest method names
- **platform:** Simplify network handling and logging
- **server:** Add ScorelineServer unit tests and benchmark
- **client:** Add ScorelineClient unit tests and benchmark
- **coverage:** Measure all of common and time NeoForgeGameServer
- **spec:** Add open question on the TAB list in singleplayer
- **spec:** Decide the v0.3 TAB view, logo and docs address
- Ignore brainstorming sketches
- **spec:** Allow own benchmarks for methods an operation reaches
- **plan:** Add v0.3 implementation plan
- **plan:** Split Task 6 into tested parts and a thin TabView
- **clientcheck:** Add the client startup check
- **clientcheck:** Run the client startup check on pull requests, nightly and before a release
- **docs:** Add the docs site with download, install and TAB list pages
- **docs:** Build the docs strictly and publish them with mike
- **spec:** Announce a release when its draft is published
- **release:** Add each published release to update.json
- **release:** Upload each release to CurseForge after approval
- Remove the stray heading at the end of CHANGELOG.md
- **plan:** Tick the CurseForge secret, variable and environment
- **spec:** Give v0.3 and v0.4 a summary without configurable columns
- **clientcheck:** Make the screenshot summary step valid YAML
- **spec:** Answer the open points v0.3 settled
- **plan:** Tick the strict docs build and the performance comparison
- **clientcheck:** Give the client OpenGL on the Linux runner and fail fast without it
- **plan:** Note the Linux runner's OpenGL driver and the client check's safety nets
- **plan:** Update checklist items to completed state
- **clientcheck:** Open the client's window through EGL on the Linux runner
- **plan:** Note that SDL needs EGL on the Linux runner
- **spec:** Record how the client startup check runs on the Linux build machine
- **perf:** Fail a benchmark run that prints nothing for five minutes
- **docs:** Commit to gh-pages as the release workflow's GitHub App
- **release:** Run the release checks as parallel jobs
- **release:** Stop waiting for the release pull request when a check fails
- **nightly:** Run the nightly checks as parallel jobs
- Cancel a pull request's older run when a new push arrives
## 0.2.0 - 2026-11-22

### Features

- **protocol:** Implement Scoreline v0.2 network protocol
- **protocol:** Add GoldenWriter and update protocol files
- **RequestGate:** Implement RequestGate class for stat requests
- **RequestTimer:** Implement request timing logic
- **platform:** Add network service for channel checks and sending
- **protocol:** Add server and client sides of the stats exchange
- **neoforge:** Register payloads and forward game events

### Fixes

- **release:** Update next-version.sh script: no tag is an error
- **constants:** Make Constants class final and private constructor
- **server:** Handle stats request rejection for clients without channel
- **goldens:** Refuse to regenerate protocol folders that a release contains

### Other

- **spec:** Update design spec with new details
- **spec:** Update graph state and deletion details
- **spec:** Correct recording detail levels in spec
- **spec:** Add v0.14 storage review details
- **.gitignore:** Add .claude directory to ignore list
- Remove the author byline from the spec and the v0.1 plan
- **spec:** Use vanilla stat names and fail releases without a tag
- **plan:** Add v0.2 implementation plan
- **common, platform:** Format private constructors on one line
- Add missing Javadoc to template classes
- Assign publishing properties with '=' for Gradle 10
- **payload:** Add unit tests for Hello, PlayerStats, StatsRequest, and StatsResponse payloads
- **RequestGate:** Add unit tests for RequestGate functionality
- **spec:** Enhance hello payload handling for mixed versions
- **RequestTimer:** Add comprehensive unit tests for RequestTimer functionality
- **spec:** Answer the open point on payload size limits
- **coverage:** Measure all classes by default, per class and in total
- **spec:** Add performance comparison, profiling and thorough checks to v0.2
- **plan:** Add performance comparison, profiling and thorough checks to v0.2 plan
- Plan game tests with a mock client that exchanges payloads
- **plan:** Record Task 6 findings on source set, handler tick and test filter
- **gametest:** Add game tests with a mock client for the stats exchange
- Add spark to local runs through CurseMaven
- **spec:** Rework the test setup
- **plan:** Rework the plan to match the spec changes
- **protocol:** Read every golden file of every protocol version
- **payload:** Check that the largest legal request fits the server's limit
- **gametest:** Add a hostile client test and a logout test
- **gametest:** Correct what a channel version mismatch does to a client
- **gametest:** Write a coverage report of the game-test run
- **jmh:** Add JMH benchmarks with allocation and a hot-path benchmark check
- Keep library and plugin versions in a version catalog
- **perf:** Compare two versions' benchmarks with PerfCompare and a script
- **perf:** Add a manual profiling run with JFR method timing
- Add mutation testing and fuzzing
- Add the thorough-checks workflow
- Check the jar and run the smoke test on a dedicated server
- Run mutation testing when only tests change
- Write the code without equivalent mutants and raise the mutation gates to 100 %
- **plan:** Tick the checks seen on the v0.2 pull request
## 0.1.0 - 2026-11-14

### Features

- Log the loaded version on start
- **RequestBudget:** Implement RequestBudget class with tests
- **jacoco:** Integrate JaCoCo for coverage reporting
- **gametest:** Add gameTestServer configuration and smoke script
- **ci:** Add GitHub Actions build workflow

### Fixes

- **ci:** Make the release scripts executable

### Other

- Create the repository from the MultiLoader Template
- Add the design spec
- Add the v0.1 implementation plan
- Tick off Task 1 Step 3
- Remove the Fabric module
- Turn the template into Scoreline
- Name the jar scoreline-<version>+<minecraft>-<module>.jar
- Note the VS Code Gradle import setting in Task 2 Step 3
- **build:** Add JUnit 5 dependencies for unit testing
- Add Task 5 code style check to the v0.1 plan
- Check the code style with Spotless
- Reformat the Java code to the shared formatter profile
- Fail the build when tests fail
- Test: fail the build when tests fail
- Add the version scripts for releases
- Add the release workflow and changelog config
