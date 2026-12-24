# Scoreline – Design Spec

Nov 11, 2026

## Overview

Scoreline is a Minecraft mod that shows player statistics as extra columns in the TAB player list and, from v0.8, as graphs of each stat over time. It is a public mod for CurseForge and Modrinth, targeting NeoForge 26.3 and servers with up to 50 players first.

**Goals**

- Pressing TAB shows a clean, readable list of online players with stats each player chooses.
- The whole server lifetime can be explored in a graph that feels instant, for all 50 players at once.
- The server never lags because of the mod.
- Other loaders and larger servers can be supported later without redesign.

**Roadmap**

| Step | Theme | Content |
| --- | --- | --- |
| v0.1 | Skeleton | Empty mod that loads on NeoForge 26.3; the request budget as first tested logic; build workflow with unit tests, smoke test and coverage gate; release flow up to GitHub Releases |
| v0.2 | Protocol | Hello payload, request and response for playtime and deaths; game tests; stored example messages; performance comparison between versions, mutation testing and fuzzing on pull requests; spark for local runs |
| v0.3 | TAB view | Scoreline's own player list with two fixed columns; logo; client startup check; first CurseForge upload (alpha); docs site with install, download and player page; NeoForge update check |
| v0.4 | Settings | `ClientSettings` and `ServerSettings`, YACL settings screen, refresh interval and request burst, time format, configuration reference |
| v0.5 | Stat picker | Native stat picker, all stats selectable, six stat columns with a choice of header style, scrolling the TAB list with a scroll bar, Scoreline's own settings screen in place of YACL; beta from here on |
| v0.6 | Stats API | Stat providers, vanilla stats on the same interface, stats about items, blocks and mobs, formats, API jar on Maven Central, developer guide and Javadoc |
| v0.7 | Stat modes | A mode per stat, each player chooses who sees their stats, join notice; stat columns per server or world, server settings per hosted world |
| v0.8 | History graph | Built in three parts. Part 1: the graph screen with lines, ranges and overview strip, on generated data. Part 2: recording, the history engine with all levels and retention, and a first debug command. Part 3: tile protocol and client cache, which connect the two |
| v0.9 | Graph interaction | Selecting players, hover box, prefetching, remembered state |
| v0.10 | History privacy | Detail limits for others, deletion, graph access, allowed players, docs |
| v0.11 | Server load and operators | Shared snapshot, change tracking, server settings for operators |
| v0.12 | Public launch | Fabric build (also for Quilt), also of Example Mod, the same game tests and client check on every loader, Modrinth, releases per Minecraft version, daily version check with a manual run for older Minecraft versions, project pages |
| v0.13 | Combined stats | Totals over tags in a Tags tab of the stat picker; API stats made from other stats (sums, formulas, value functions that declare what they read), each with the strictest mode of its inputs |
| v0.14 | Storage review | Decide from measured data whether levels and tiles change; if so, the new level table, packed files and the conversion of existing data |
| v1.0 | Stable | Stabilization after real-server testing; API declared stable |
| Later |  | A view that includes offline players, support for larger servers, ports to popular Minecraft versions before 26.1 |

Each step gets one or more implementation plans and ends with something that can be tried out.

**Parts and pre-releases:** a version too large for one plan is built in parts. Each part has its own plan and pull request, and the version is released after the last one. A part worth trying out earlier is published as a pre-release, such as `v0.8.0-alpha.1` (see Pre-releases). A step that belongs to no feature and brings nothing for players is named after the version before it, with a third number and without a tag: v0.2.1, v0.3.1 and v0.5.1.

| v0.8 | Published as |
| --- | --- |
| Part 1: graph screen | Not published: it shows invented values |
| Part 2: recording | `v0.8.0-alpha.1`, so servers that want to test can start collecting history |
| Part 3: graph data | `v0.8.0` |

**Renumbered in December 2026**, after v0.5, so the graph comes before the work that only the public launch or many players need. Plans up to v0.6 and older commits use the old numbers:

| Old number | Theme | Now |
| --- | --- | --- |
| v0.7 | Snapshot | v0.11; a first debug command in v0.8 |
| v0.8 | Stat modes | v0.7; the server settings for operators in v0.11 |
| v0.9 | Public launch | v0.12 |
| v0.10 | Recording | v0.8, part 2 |
| v0.11 | Graph basics | v0.8: the screen in part 1, the tile protocol in part 3 |
| v0.12 | Graph interaction | v0.9 |
| v0.13 | History privacy | v0.10 |
| v0.14 | Storage review | v0.14 |

## Scope

v0.1 to v0.7 build the TAB leaderboard for online players in small steps; v0.8 to v0.10 add recorded history and graphs; v0.11 and v0.12 prepare and make the public launch; v0.13 combines stats; v0.14 reviews the storage layout with measured data; v1.0 stabilizes.

**v0.1 to v0.7: the TAB leaderboard**

- **v0.1 Skeleton:** an empty mod that loads on NeoForge 26.3, with the build-and-test workflow and the release flow up to GitHub Releases. The request budget is built here as the first tested logic, so the tests and the coverage gate have something to measure.
- **v0.2 Protocol:** hello payload, request and response. The server answers with playtime and deaths for online players. Each side falls back to vanilla behaviour if the other lacks the mod. From here on, the performance of the new code is compared with the old: allocation on every pull request, time nightly and before each release (see Testing), so later work on larger servers has a baseline to compare with.
- **v0.3 TAB view:** Scoreline's own player list replaces vanilla's and shows playtime and deaths, in vanilla order. The logo. First alpha upload to CurseForge. Docs site with a download page. NeoForge tells players when a newer version exists (see Update check).
- **v0.4 Settings:** settings layers, YACL settings screen (optional, client only), server settings for the refresh interval and the request burst, changed live on a game that runs its own server; a choice of time format: labeled, digital or decimal.
- **v0.5 Stat picker:** up to six columns per player, chosen from all statistics (general, per-item, per-block, per-mob). The TAB list can be scrolled. Scoreline draws its own settings screen, so every player has one and YACL is no longer needed. First beta, so the CurseForge project shows up in search.
- **v0.6 Stats API:** other mods can add stats; these are selectable like vanilla stats, and the stat picker names the mod a stat comes from. Formats with options. Separate API jar.
- **v0.7 Stat modes:** a mode per stat; each player chooses who sees their stats: everyone, teammates or nobody; join notice. They come before the history, so nothing is recorded or drawn that a player or an admin could not switch off. The stat columns can differ per server or world, and each world a player hosts has its own server settings, as its stat modes should fit that world.

**v0.8 to v0.10: history and graphs**

- **v0.8 History graph,** in three parts:
  - **Part 1, graph screen:** the graph screen on generated data: one stat at a time, one line per player, lifetime overview, time ranges. It comes before the recording, so it shows which data a graph needs while levels and encoding can still change freely. Nothing is sent or stored, and no published build opens the screen (see Where the graph's data comes from).
  - **Part 2, recording:** all stats except those set to Off are recorded at four levels of detail. A first debug command shows the recording's sizes and timings. It is published as an alpha, so servers can collect history before the graph arrives. Its plan decides whether history recorded by the alpha stays usable in v0.8.0, and the alpha's release notes say so.
  - **Part 3, graph data:** the tile protocol and the client cache connect the screen with the recorded history. Players can open the screen from here on.
- **v0.9 Graph interaction:** selecting players, hover details, prefetching, remembered state.
- **v0.10 History privacy:** detail limits for other players' history, deletion of history, graph access, and a list of allowed players for each player.

**v0.11 to v1.0: launch and stability**

- **v0.11 Server load and operators:** the shared snapshot and the change tracking replace direct reads and comparisons. Those are expected to be fast enough for up to 50 players; the debug command from v0.8 shows whether that holds, and if not, this step moves forward. Operators of a dedicated server change the server settings while it runs, in the settings screen or by command, with a permission per setting that permission mods can grant or deny.
- **v0.12 Public launch:** Fabric build, whose jar is offered for Quilt too, publishing to Modrinth as well, releases per Minecraft version, daily version check, project pages (see Minecraft versions and loaders). It comes before the storage review, which needs figures from real servers.
- **v0.13 Combined stats:** players pick totals over tags, such as both diamond ores together, in a new Tags tab of the stat picker, and mods define stats made from other stats: sums, formulas, and value functions that declare what they read. Each takes the strictest mode of its inputs. It comes after the public launch, when every privacy rule is in place and the Fabric build shows whether Fabric names the convention tags as NeoForge does (see Combined stats under Stats API).
- **v0.14 Storage review:** the levels and tiles are checked against figures measured on real servers, and changed if the figures support it (see Review of levels and tiles).
- **v1.0 Stable:** fixes from real-server testing; the API is declared stable; the changes listed under Changes due with v1.0.

**Changes due with v1.0**

Everything that is postponed to v1.0 is listed here, so nothing is forgotten when it comes.

| Change | Why it waits for v1.0 |
| --- | --- |
| The channel version goes to `"2"` | Clients and servers before v1.0 are then refused, and Scoreline does that only with a major version (see Mixed mod versions) |
| The hello loses its seconds field | Only clients before v0.4 read it; removing it breaks the format |
| The response gets real gaps for missing values, in place of the reserved number (see No value) | It changes the format of a released payload |
| The API represents "no value" without the constant `NO_VALUE`; how is decided with v1.0's plan | The compiler copies the constant's number into every mod that uses it, so those mods must be compiled again |
| The old channel's golden files are deleted | No peer can send those messages any more |
| The compatibility guarantee starts, with its check before each release | Mixing versions is not guaranteed before v1.0 |
| The API loses its experimental mark and follows semantic versioning | Until then it may still change |
| The docs keep one version per minor release whose docs changed | Until then only the latest docs are published |

**Out of scope for now**

- Offline players in the TAB list.
- Sorting the TAB list by a stat.
- Web dashboard or database storage.
- Forge. It needs a module of its own, ForgeGradle 7 as a third build plugin beside ModDevGradle and Loom, and its own networking and test glue. The MultiLoader Template dropped it for 26.1. It is looked at again with a port to Minecraft 1.20.1, where most modded players use it. Decided in December 2026.
- Minecraft versions before 26.1, until v1.0 (see Minecraft versions and loaders).

## Project structure

The project uses the MultiLoader Template: almost all code lives in a shared module, and each loader gets a thin module with only the glue.

| Module | Content |
| --- | --- |
| `common` | Stat providers, payload definitions, TAB view (with the mixin that puts it in place of vanilla's list), settings, history engine, graph view |
| `api` | The small public API for other mods, from v0.6. Published as its own jar on Maven Central, for other mod developers to compile against; one jar for every loader, because it uses only vanilla classes. Players install only the one Scoreline jar, which contains the API too |
| `neoforge` | Payload registration, mod start, config screen hook. Built and tested from v0.1 |
| `fabric` | Same glue for Fabric. Removed in v0.1 and re-created from the then-current template for the public launch in v0.12. Its jar runs on Quilt too, so Quilt has no module |

**Rules**

- Loader modules contain no logic, only registration.
- Components that may be replaced later sit behind one class or interface that the rest of the code uses: the config files behind `SettingStore`, the history behind `HistoryStore` (storage), the data sources behind stat providers.
- Code that needs no Minecraft classes (encoding, levels, rate limiting, baseline and decrease rules) is kept free of them so it can be unit tested.
- Shared code may use Minecraft classes, but never reaches global game state itself (the loader's services, the client or server singleton). It gets what it needs (network access, the online players, key state, the time) as parameters from the loader module, so it can be unit tested with fakes. The one exception: facts about the loader that never change while the game runs (its name, whether it is a development environment) may be read through the loader's services at startup.
- Code that decides what to draw is kept apart from the code that draws (see Testing). Every code review checks this split.

**Dependencies**

| Dependency | Why | Notes |
| --- | --- | --- |
| YetAnotherConfigLib (YACL) 3.9.7+ | Settings screen | v0.4 only, optional and on the client only: without it Scoreline runs with the settings from its files and has no settings screen. From v0.5 Scoreline draws its own settings screen and needs no YACL (see Configuration). v0.1 to v0.3 and v0.5 on have no required dependencies |
| Mod Menu (Fabric only) | Config button in the mod list | Optional, from v0.12 |

**Names and places**

| Item | Value |
| --- | --- |
| Repository | `4Source/scoreline-minecraft-mod` on GitHub |
| Mod ID | `scoreline` |
| Java package | `io.github.foursource.scoreline` (a package part cannot start with a digit, so the name is written out) |
| Group for the published API jar | `io.github.4source`. Maven Central grants the group of the GitHub account that publishes, and `foursource` is another account there. A group, unlike a package, may have a part that starts with a digit. Decided in v0.6; `io.github.foursource` before |
| Target | Minecraft 26.3, NeoForge first |
| Design documents | `design/spec.md` (this spec) and `design/plans/` (one or more plans per step). Once in the repository, that copy is the one that counts |
| User documentation | `docs/` (the MkDocs pages) |

## TAB view (v0.3, extended in v0.4 to v0.6)

Scoreline draws its own player list in place of vanilla's while the player-list key (TAB by default) is held. It looks and sorts like vanilla's and adds up to six stat columns between each player's name and the ping icon, which stays rightmost. It is shown on every server; without a hello from the server it simply has no stat columns.

Vanilla's list (`PlayerTabOverlay`) lays everything out in one long method, caps the list at 80 players, and squeezes its columns when they no longer fit the screen, so text overlaps. Hooking into that method at several points to add columns, a header row and a different split would be fragile and could not be unit tested. Scoreline's own view keeps its layout in plain code that can be.

**v0.3**

- **Columns:** two fixed columns, playtime and deaths.
- **Implementation:** a mixin in `common` replaces the call that draws vanilla's list with Scoreline's view, so it works on every loader. Vanilla's own list stays untouched. No new key binding: the view uses vanilla's player-list key.
- **Other mods:** the hook wraps the call in a way that chains with other mods hooking the same call (MixinExtras `@WrapOperation`), so two such mods do not crash the game. Changes other mods make inside vanilla's list (for example ping numbers or styling) do not appear in Scoreline's view; the install page says so.
- **When it shows:** when vanilla would show its list, and also where vanilla hides it, if there are stat columns to show. Vanilla hides its list on a game that runs its own server (singleplayer, or the host of a LAN world) with at most one player listed and no scoreboard objective in the list slot. Scoreline's view shows there too if the server sent a hello and the game or the server knows the stat of at least one chosen column, so nobody needs an objective to see their columns. Without such a column, vanilla's rule stays.
- **Requests:** the client asks for stats only while the view is actually shown and the server sent a hello. This includes a player alone in singleplayer.
- **Kept from vanilla:** only players the server lists; vanilla's order (the server's tab-list order, then spectators last, then team, then name); player heads (only on online-mode servers, as in vanilla); names with team colours and display names (`getNameForDisplay`); ping icons; the server's header and footer; the scoreboard objective in the list slot, drawn as in vanilla (a number, or hearts including their blinking) right after the name; unlike vanilla, with a heading when the objective has a display name of its own (see Header row). Vanilla's sprites (ping, hearts) are drawn from the game's own resources; no vanilla code or texture is copied.
- **Order of a row:** head, name, objective, stat columns, ping.
- **Header row:** the stat name above each stat column, using Minecraft's translated stat names, on one line, and the objective's display name above the objective column. The objective gets a heading only when its display name was set and is not blank: vanilla uses the objective's internal name when none is given, which is not meant for players, so that one is not shown; a display name with the same text as the internal name and no style of its own counts as not set. Stat names are grey; the objective's display name keeps its own colour, and is grey where it has none; the header row has no row background, so it is not read as a player. There is a header row when at least one shown column has a heading, so a list whose stat columns are all left out (see below) has one only for the objective's heading. On a server without Scoreline the list therefore differs from vanilla's when the objective has a display name.
- **Long header names:** a name wider than its column scrolls, like vanilla's button labels: it stands still at its start for about 1.5 seconds, scrolls to its end, pauses, and returns. Only names that do not fit scroll, and all scrolling text (headers, and player names and objective values that do not fit, see below) moves in sync. A stat column is as wide as its widest value, but at least about eight characters, and as wide as its header when there is room for it. The objective column likewise widens for its heading when there is room, but only when some player shows an objective, so an empty column never appears for a heading alone.
- **Optional icon:** a header may show an icon in front of its name. v0.3 has none; from v0.5 item and block stats show their item, depending on the header style the player chooses (see v0.5); mob stats, general stats and blocks without an item (such as fire) have none; API stats show the item they are about, or one their mod names (v0.6). Text is always there, icons are an addition.
- **Formatting:** values look exactly as on the vanilla statistics screen, right-aligned. Damage is the exception from v0.6: it is written with one decimal and grouped like every other number (`1,234.5`, where the statistics screen shows `1234.50`), as an API stat with one decimal place is. From v0.4 time values use the labeled time format by default, and a player may choose the digital or the decimal one instead (see v0.4).
- **Missing data:** a column shows "–" until the first response arrives.
- **Rows:** one list of at most 20 rows, as in vanilla, and fewer if the screen is too short for 20 rows plus the server's header and footer. Unlike vanilla, the list never wraps into a second list beside the first: with stat columns a slot (one player's entry: head, name, objective, stat columns, ping) is wide, lists side by side do not go well with scrolling, and that code would be thrown away when scrolling comes. Columns are never squeezed and nothing is drawn off the screen. If not all players fit, the last row shows "+N more" instead of a player, where N counts the players below the last one shown. Until scrolling comes in v0.5, a server with more than 20 players therefore shows 19 of them and "+N more" (21 players: 19 and "+2 more"). From v0.5 the list scrolls instead: every row shows a player, and a scroll bar replaces the "+N more" row (see v0.5).
- **When the list is too wide:** long display names (rank prefixes), hearts and, from v0.5, six stat columns can make the list wider than the screen. Then, in this order: the objective and the stat columns give up the room for their headings, the objective down to its widest value and the stat columns down to their widest value or eight characters (the headings scroll); names narrow, down to about eight characters, and a name that does not fit scrolls like a header, so the end of the name, where the player's own name usually is, is never cut off; stat columns narrow to the wider of their widest shown value and four characters (their headers scroll in the narrower space); if it still does not fit, stat columns are left out from the right; if even that is not enough, the objective narrows and a value that does not fit scrolls like a header (hearts always fit). Room that a step frees is given back in the reverse order: first the stat columns still shown widen back to the width of their values, from the left, then names grow, but never wider than the widest name, and last the objective and then the stat columns widen for their headings, from the left. Names get room before headers, because a scrolling header is expected and a scrolling name is not.
- **Ready for scrolling:** the layout takes the first row to show (always 0 in v0.3), so scrolling can be added in v0.5 without a redesign. It keeps that row within bounds, so the list stays full: scrolling stops when the last player reaches the bottom row, and a list that gets shorter while scrolled moves back up. It returns the row it used, which the code that decides each frame keeps for the next one.
- **Deciding and drawing:** a plain-Java layout class decides widths, rows, scroll positions and the "+N more" row (from v0.5 the scroll bar) from the list of players, their values and the screen size. It is unit tested, for example with 1, 20, 21 and 50 players and with long and short header names. The drawing code only carries out its result.

**v0.4**

- **Time format:** one of three. Labeled (the default) writes whole units, each with its letter: `01 h 30 m 00 s` below a day, `3 d 04 h` below a year, `2 y 147 d` from a year on. Digital writes elapsed time as a stopwatch does, hours, minutes and seconds with colons: `01:30:00`; the hours keep counting past a day (`76:05:06`), grouped like counts from a thousand on (`8,760:00:00` for a year), so it never shows days or years. Decimal writes the largest unit with two decimals, as vanilla's statistics screen does (`1.50 h`). A negative time gets a leading minus (`-01 h 30 m 00 s`, `-01:30:00`, `-1.50 h`): vanilla's stats never go below zero, but a stat added through the API may.

**v0.5**

- **Columns:** up to six, chosen by the player from all statistics. Six rather than four, decided in v0.5: a request may carry up to 16 stat IDs, so the protocol needs no change, and on a narrow screen the rules for a list that is too wide leave the extra columns out from the right, so they cost nothing there.
- **Scrolling:** the list scrolls when not all players fit, with the mouse wheel while the list is shown, one row per step; the wheel then does not change the hotbar slot. A thin scroll bar at the right edge of the list shows the position and the share of players in view, as in vanilla's scrolling lists; there is none when every player fits. Every row shows a player, so there is no "+N more" row any more. Decided in v0.5: a scroll bar rather than "+N" rows above and below, because it costs no row and reads like every other scrolling list of the game.
- **Names:** a column header always shows the stat's translated name; there are no custom labels. Minecraft's stat names are fully translated, and mods using the API must supply translatable names. Long names scroll (see v0.3).
- **Header style:** a general stat is named by its own translated name ("Jumps"). A per-item, per-block or per-mob stat is named by its object and its stat type, as the vanilla statistics screen names them ("Diamond Ore: Times Mined", "Zombie: Killed"). The player chooses one style for these headers: icon, name and type (the default); name and type; or icon and type ("Times Mined" after the diamond ore icon). Mobs, and blocks without an item (such as fire), have no icon, so their stats always show name and type, whatever the style. A mob's own icon, from its spawn egg or set by a mod through the API, is left for a later version (decided in v0.6).

**v0.6**

- **API stats:** columns can show stats from other mods, written in the format their mod chose (see Stats API). A stat with a type follows the header style like an item stat ("Wizards: Reputation"); one without a type always shows its name, with its icon in the styles that show icons. The header does not name the mod, because it has too little room.
- **No value:** a player for whom a stat has no value shows "–", as before the first response.

## Networking (v0.2, extended up to v0.11)

The client asks for data only while TAB is held, and the server answers only that client.

1. **Hello (server → client, on join):** protocol version, refresh interval (in milliseconds from protocol version 2, and in whole seconds for older clients), the stat modes, and the definitions of API stats (see What the hello says about API stats). The table below shows which part arrives in which step.
2. **Request (client → server, on TAB press):** the stat IDs of the player's configured columns.
3. **Response (server → that client):** for each online player, the UUID and the requested values.
4. **Refresh:** while TAB stays held, the client repeats the request at the announced interval.

**Server rules**

- Unknown stat IDs and stats whose mode hides them from the requesting player are ignored.
- Each player has a request budget that refills over time: one request per refresh interval less a headroom of 1 %, rounded up to whole milliseconds and at least 1 ms; with a burst set by the server (five by default). A client that keeps to the interval never runs out; the burst absorbs a few extra requests (TAB pressed again, network delay), and the headroom returns them over time. A change of the interval or the burst changes the budget of every player at once: a smaller burst takes effect with the player's next request, a larger one fills up over time.
- **Shared snapshot (from v0.11):** once per refresh interval, and only if someone requested data recently, the main thread copies the requested stats of all online players into a fixed snapshot. Requests are answered from that snapshot off the main thread, so the main thread's work does not grow with the number of players holding TAB.
- Until v0.11, values are read directly on the main thread. Nothing ever touches the disk.

**Compatibility**

- No hello received means the server lacks the mod: the client sends nothing.
- A vanilla client on a modded server never sends requests, so nothing breaks.
- Payloads are vanilla `CustomPacketPayload` classes with `StreamCodec`, defined once in `common`. Only their registration differs per loader.

**Mixed mod versions**

Only the server announces its protocol version; the server never learns the client's. So the client decides what is sent in both directions:

- The server sends nothing unasked except the hello. Every other server message answers a client request.
- The client uses only features that both its own protocol version and the server's announced one have.
- A released payload's format never changes within a channel version (see below). A new shape is a new payload type. The only exception is the hello, which may grow by fields appended at its end; older clients skip them.
- **Two version numbers:** the channel version (NeoForge's, given when the payloads are registered; `"1"` since v0.2) and the protocol version in the hello, read like `channel.protocol`. The protocol version counts compatible changes: new payload types, fields appended to the hello, and new kinds of stat ID that the server answers, such as the tag totals of v0.13 (an older server ignores an ID it does not know, so only the client needs to know which kinds the server answers). The channel version is raised only for a change that breaks compatibility, such as a payload whose format changes or loses a field. When a modded client joins a modded server, NeoForge compares the channel versions and refuses the login if they differ, naming Scoreline in the message (NeoForge 26.3, `NetworkComponentNegotiator`: an optional channel may be missing on one side, but if both sides have it, the versions must match). So a break shows as a clear refusal instead of wrong data, and the player knows to update. A vanilla client or server is not affected. The protocol version never starts again: it keeps counting across channel versions, so a version number in a log names exactly one format and the golden file folders stay unique. At a channel break the old channel's golden files are deleted, because no peer can send them any more (they stay in the old releases), and the check of released example messages skips releases with an older channel version. A channel version change needs a new major version of Scoreline (see What is guaranteed); a new major version may come without one, for example for an API change.
- A new login forgets the previous server's hello and values, also when a proxy (for example Velocity) moves the player to another server without disconnecting; the new server's hello follows its login.
- A later hello on the same connection replaces the earlier one: version and interval. It is not a TAB press, so it sends nothing by itself; while TAB is held, the next request is due one new interval after the last one. A hello with an invalid version is ignored and changes nothing.
- **What is guaranteed:** from v1.0 on, a client keeps working with every newer server of the same major version, and a server with every older client of it. A new major version may drop this. Before v1.0, mixing versions is designed to work but not guaranteed. The guarantee is checked before each release (see Testing, Gates); if keeping it ever costs too much, the window is narrowed in this spec first.

**By version**

| Step | Hello payload carries | Request carries |
| --- | --- | --- |
| v0.2 | Protocol version, refresh interval (fixed at 2 seconds) | The stat IDs wanted; the client always sends playtime and deaths |
| v0.4 | Protocol version 2. Refresh interval from the server config, also in milliseconds (an appended field; the seconds stay for older clients, rounded up); sent again when the host of a singleplayer or LAN game changes it | Unchanged |
| v0.5 | Unchanged | The player's chosen stat IDs |
| v0.6 | Protocol version 3. Definitions of API stats, in the player's language; sent again when the player changes the language | Unchanged |
| v0.7 | Stat modes, as the default mode and the exceptions by stat ID or category, so the client offers only visible stats; sent again when they change | Unchanged |
| v0.11 | Unchanged | Unchanged; answers come from the shared snapshot |
| v0.13 | Protocol version raised. Names of tags that only the server can translate, from mods that are only on the server, in the player's language | Tag totals, as stat IDs |

The request and response formats are the same from v0.2 on, and the hello payload starts with a protocol version, so later versions extend the protocol without breaking older clients (see Mixed mod versions).

v0.7 adds payloads for reading and changing the player's own choice, and v0.10 for the list of allowed players (see Who sees a player's stats under Privacy). The server answers only the client that asked, and a client can change only its own player's entries. Each step raises the protocol version.

v0.11 adds payloads for reading and changing the server settings (see Operators and permissions). The client sends a request (which settings it may change, or a change), and the server answers only that client, so the server still sends nothing unasked except the hello. They raise the protocol version.

A vanilla stat's ID is Minecraft's own stat name, the one scoreboard objectives use: for example `minecraft.custom:minecraft.play_time` or `minecraft.mined:minecraft.diamond_ore`. `minecraft:play_time` alone is not unique, because it only names the value inside the stat type `minecraft:custom`. API stats use IDs such as `questmod:quests_completed`, and a stat about an item, block or mob one built like Minecraft's: `shopmod.times_sold:minecraft.diamond_sword`.

**What the hello says about API stats (v0.6)**

- **Only API stats.** The client needs no list of the other stats: NeoForge checks at join that the client has every entry of the server's stat, item, block and mob registries, and refuses it otherwise. A list of all would be about 8,000 IDs.
- **Content:** per mod its ID and display name, and per definition everything the client needs to show it: ID, name, type, kind, format, icon and what it is about. The value function stays on the server.
- **Names** travel as the translation key and a text. The client uses its own translation of the key if it has one, so a resource pack or the mod itself on the client wins; otherwise the text. The server takes the text from the mod's language file for the player's language (which every client reports at login and after a change), else from its English one. Where neither has one, the text is left out, so the client shows its own translation or the key, and a warning in the log names the key, unless Minecraft's English file has it: a mod may use Minecraft's keys, which every client knows, so the server never looks up Minecraft's texts for the client. The same goes for types and unit texts. Decided in v0.6: names in the hello rather than in a request and response of their own, because a server has a few dozen API stats, and a header would have no name until the answer came.
- **A group is one definition:** a stat about an item tag, or about every item, is sent once. The client knows the tags, because the server sends them to every client, and works out the stats itself; it does so again after the tags change (`/reload`).
- **Limits:** at most 1,000 definitions, and a maximum length for every ID, key and text, so that the largest legal definitions take at most half of Minecraft's limit of 1,048,576 bytes for one payload. Definitions over the limit are left out, with a warning naming the mod. Without this, one mod could make the hello megabytes large: NeoForge would split it and slow every join, and where a loader does not split payloads, players with Scoreline could not join.
- The whole hello, with every field at its largest, must stay below Minecraft's limit. A test builds it and checks its size; a new field changes the payload's constructor, so the test does not compile until it fills that field too.

**No value (v0.6)**

A player may have no value for a stat: no account, no race finished. From v0.7 the server also leaves out values that a stat mode or the player's own choice hides from the requester. The response has exactly one number per player and stat, so the smallest `long` (−9,223,372,036,854,775,808) is reserved for "no value", and the client shows "–". A client before v0.6 would show the number itself.

Decided in v0.6: a reserved number rather than a response with real gaps. The gaps would need a second response payload beside the old one until v1.0, or a new channel version, which locks out every older client. The reserved number costs 10 bytes per missing value. With v1.0 the channel changes anyway, and the response then gets real gaps (see Changes due with v1.0). The API's constant for it, `NO_VALUE`, stays until then; v1.0 represents "no value" differently in the API too. Until v1.0 any version may break the API, so nothing is prepared for that change now.

## Configuration (v0.4, extended in later steps)

Scoreline's own `ClientSettings` and `ServerSettings` classes store the config files as JSON, with the Gson library that ships with Minecraft; all other code reaches the settings only through them. In v0.4 the optional mod YACL drew the settings screen, and without it the settings could only be changed in the files. From v0.5 Scoreline draws the screen itself, from vanilla's widgets, so every player has it, it looks like the game's own options screens, and a new Minecraft version never waits for a YACL build. Decided in v0.5: the stat picker and the column buttons are Scoreline's own screens anyway, which left YACL only the frame, the tabs and Save; vanilla has widgets for all of it (tab bar, options list, cycle buttons, sliders, text field).

Each setting is defined once in code: its key in the file, default, allowed values, the version it arrived in, and its translated name and description. The same definition feeds the file, the settings screen and the facts of the configuration reference (see Documentation). A value outside the allowed values, or one that cannot be read, is replaced by the nearest allowed value or the default, and a warning is logged; a file that cannot be read at all leaves every setting at its default and is not overwritten. After reading, the file is written with the values in use whenever it differs from them: when it is missing, lacks a key, or held a value that was corrected; a file that already holds them is left as it is, byte for byte. So the file always shows every setting with the value Scoreline uses, and Save writes only the player's changes. Decided in v0.5: before, an existing file kept a corrected value and lacked a new setting's key until a Save of any other setting wrote both, unseen by the player.

A modpack can ship its own defaults in the game's `defaultconfigs/` folder (NeoForge's place for them, `defaultConfigPath` in `fml.toml`), as a file of the same name. Each setting takes its value, key by key, from `config/`, else from `defaultconfigs/`, else the mod's default. So a key a modpack update adds to its defaults also reaches players who already have a config file, as long as that file lacks the key; the next start then writes it to their file, so a later change of that default no longer reaches them, as with NeoForge's own configs. Scoreline only reads the modpack's file and never writes it; its values follow the same rules (corrected with a warning; an unreadable file is skipped with a warning). NeoForge applies `defaultconfigs/` only to configs registered through its own config system, so Scoreline does this itself.

**Where the files lie (from v0.7)**

| File | Holds |
| --- | --- |
| `config/scoreline/scoreline-client.json` | The client settings; its stat columns are the player's preference |
| `config/scoreline/scoreline-client-servers.json` | What differs per server the player joins: a dedicated server, a Realm, or someone else's LAN world |
| `config/scoreline/scoreline-server.json` | The server settings of a dedicated server |
| `<world>/serverconfig/scoreline-client.json` | What differs in this world, for the player whose game runs it (singleplayer, or the host of a LAN world) |
| `<world>/serverconfig/scoreline-server.json` | The server settings of this world, when a player's game runs it |

- A modpack's defaults lie in `defaultconfigs/scoreline/`, for `scoreline-client.json` and `scoreline-server.json` only. A new world starts with them, else with the mod's defaults.
- Files in the places used before v0.7 are ignored and not moved: all versions up to then together have too few downloads to be worth the code.
- The docs tell modpack authors not to ship `scoreline-client-servers.json`, as it names the servers they play on.

Decided for v0.7:

- **Server settings belong to the world** on a game that runs its own server, because stat modes fit one world and not every world the player hosts. There is no general file that worlds override: each server has one place for its settings. A dedicated server keeps them in `config/`, so restoring an old world does not bring back looser stat modes.
- **`<world>/serverconfig/`** rather than a folder of Scoreline's own, because NeoForge creates it in every world for settings per world, so it is where people look.
- **One file for all servers** rather than one per server, as it holds only a few stat IDs for each. It is apart from the client settings, so a modpack can ship those without the servers its author plays on.

**The settings screen**

The screen opens from the mod list's Config button. It has one tab per area, and shows a tab only once it holds a setting:

| Tab | Since | Holds |
| --- | --- | --- |
| General | v0.4 | The time format, the column header style, from v0.5 the stat columns, and other settings of the whole mod |
| Server | v0.4 | The server settings: on a game that runs its own server; from v0.11 every setting the server lets the player change (see below) |
| Graph | v0.8 | The graph screen's settings, such as the tile cache size |

From v0.5 (Scoreline's own screen):

- **Rows:** the row under the pointer is highlighted, as in the stat picker. Each setting is one row, except one that holds a list (see Groups): its name on the left, its control on the right, showing only the value, as the name stands beside it, and its reset button, which sets the default ("Reset to default" as its tooltip), at the far right (as in YACL and in vanilla's key binds screen). The name starts and Reset ends the same inset from the column's edge and from the vertical line as the panel keeps; while the list scrolls, its scroll bar takes the vertical line's place. A control is 120 pixels wide, as it shows only the value, and the name takes the rest of the row; a name too long for its room scrolls as vanilla's button labels do. A control shows only the value: a choice with an example, such as a time format, shows its example in the description panel, not on the button. Controls: a cycle button for a choice (on and off, an enum), a slider for a number in its steps and with its unit, and, in the stat columns' group, a button per column that opens the stat picker; swapping two columns happens in the picker, as a row has no room for move buttons beside Reset.
- **Groups:** a setting that holds a list, such as the stat columns, shows as a group: a heading row with an arrow (pointing right when folded, down when open) and the setting's name, then one row per entry. An entry row has no name on the left, only its control and its own reset (the entry's default) on the right, and the rows follow the list's order from top to bottom. Clicking the heading, or Enter while it has the focus, folds the entry rows in or out. A group is folded when the screen opens, so its rows do not push the settings below it out of sight, and the screen does not remember the state; while the search field holds text, a matching group shows open at first, and folding it holds until the search field is empty again, also while the search text changes. Folding or opening a group during a search does not change whether it is open once the search is cleared. The heading carries the pending mark like any setting's name, also while folded. An entry row describes the group's setting in the description panel, with the entry's own default; the heading shows no default, as each entry has its own. Decided in v0.5: the stat columns are one setting, so the file holds them as one list and reading it sees all six at once (see Client settings), and they sit on General in a group that folds, next to their header style, rather than on a tab of their own that would hold nothing else.
- **Lines and icons:** the screen's parts form one column, at most 440 pixels wide: a line below the search field and one above Save and Done, as in vanilla's options screens, and the list's darker background between them span the column's width, and the search field, the list and the panel end at its edges. The search field has the same space above and below it. Reset, the search's clear button (Lucide's funnel with a cross), the docs link, from v0.5 the stat column button and the group's arrow, and from v0.11 the lock are 12-pixel icons drawn after Lucide's (ISC licence; its notice ships in the jar beside them).
- **Description panel:** right of the list, behind a thin vertical line, a panel shows one setting: its name as a heading above a rule with the same small gap at either end, its description, the example of the chosen value where the setting has one ("Example: 01 h 30 m 00 s"), and below them its default, the version it arrived in and its key in the file, each with its label; a value too long for the panel scrolls beside its label. A link button beside the name, ending where the rule below it ends, opens the setting's heading in the configuration reference of the docs for this Scoreline version, after vanilla's question whether to open the link; until v1.0 the docs keep only the newest version (see Documentation), so the link goes to the newest docs until then; a pre-release links to the `dev` docs (see Pre-releases). The panel keeps the same inset from the vertical line as from the column's edge, so the rule, the description and a scrolling value end one inset before the edge. It shows the setting under the pointer, else the one with the keyboard focus, else the last one of these, else the list's first row, so the best match shows while a search is typed. Selecting another tab or changing the search text forgets the last one. If the window is too narrow for the panel beside the list, the panel is left out and a setting's description shows as a tooltip instead. Decided in v0.5: a tooltip alone appeared only after the pointer rested, and hid the controls below it; a panel that falls back to the last setting does not change while the pointer crosses to it.
- **Save and Done:** a change is pending until Save, which applies and stores every pending change at once (server settings as described below); each config file is written once, and if it cannot be written, none of its changes is applied, so the changes of one Save never stay half done. Save keeps the screen open, so a player can check a value and go on. Save's label counts the pending changes ("Save (2)"), and it is active only while a change is pending. Done, or Escape, leaves the screen; with changes pending it first asks whether to save them, with Save, Discard and Keep editing. A setting with a pending change, and the tab that holds it, show their name in italics with an asterisk ("Time format*"), as italics alone are easily missed. Swapping two columns in the picker is one pending change, of the stat columns setting.
- **Search:** a search field below the tab bar, with a clear button at its right end, which has the focus when the screen opens and holds up to 256 characters, filters the selected tab's settings with the fuzzy search of the stat picker (see Stat picker), matched against each setting's translated name, translated description, key in the file and the version it arrived in. The key finds a setting by the name the configuration reference gives, in any language; the version finds the settings of one release. While the field holds text, the list shows the tab's matching settings, best match first, and each tab's title shows its number of matches, so matches in other tabs stay in sight; the text stays when another tab is selected. When it is cleared, the list shows the selected tab again. A search that finds nothing in the selected tab says so in the list ("No settings in this tab match"). A match in a setting's name or key ranks above one in its version, and that above one in its description, so the setting named "Refresh interval" comes before one whose description mentions the refresh interval.
- **Deciding and drawing:** as for the TAB view, everything the screen decides (pending values, Save, Done, reset, the slider's steps, the search result, the described setting, the layout's widths, the texts) is plain Java and unit tested; vanilla's layouts place the widgets, and only the class that creates and draws them is checked on the screenshots.

**Stat columns per server or world (v0.7)**

Servers have different mods, and so different stats, but share the player's six columns. From v0.7 the columns can therefore differ per server or world.

- **Preference and differences:** the columns in the client settings are the player's preference and apply everywhere. In a world or on a server the player edits the columns of that place, and only those that differ from the preference are stored for it, so every other column follows the preference. An entry without differences is removed.
- **Applying them:** the columns shown are the preference with each stored column picked into it by the picker's rule, which swaps. So a stored column always wins and no stat shows twice, also when the preference later gets a stat this place already shows in another column.
- **Recognising a server:** by its address, in lower case and without the default port; a LAN world or a Realm by its name, as a LAN world's port changes. A changed address loses the differences, and servers behind one proxy address share them. Entries of servers that no longer exist stay: they are small, and Minecraft's server list does not hold every server a player joins.
- **Set as preference:** beside its Reset, each column has a button that makes its stat the preference; it is active when the column differs from the preference. The group's heading has one that does so for all six. If another column of the preference has the stat, the two swap there. The button's tooltip names the stat it replaces and says when two columns swap, and the description panel shows the column's preference beside its default. A press is a pending change until Save, like any other.
- **Reset** sets a column that differs from the preference to the preference, and one that shows the preference to the default, so pressing it again alternates between the two. It is inactive when the column, the preference and the default are the same. Its tooltip names the stat it sets. It never changes the preference.
- **When they can be edited:** only on a server with Scoreline, singleplayer included. Elsewhere, and in the main menu, all column controls are inactive and their tooltip says why, as a change would show no effect.

Decided for v0.7: a button that sets the preference rather than a switch between "all servers" and "this server", because the player sees what is replaced and cannot overlook which columns are edited. The price is that a change stays local until the button is pressed. Rejected: storing all six columns for a place, as a column that looks like the preference would secretly not follow it; an ID in the hello, which would tell servers behind a proxy apart but needs a protocol change and a stored ID.

**Changing server settings while the server runs**

- From v0.4 to v0.10, on a game that runs its own server (singleplayer, or the host of a LAN world), the settings screen also shows the server settings. A change takes effect when the screen's changes are saved (in v0.4 when YACL saves them), and is stored; if the file cannot be written, the change is not applied, the old value stays and the log names the file; after a change of the refresh interval, the server sends every player with Scoreline a new hello with it (see Mixed mod versions), so LAN guests get it too. The request burst is not in the hello, so its change sends nothing.
- Until v0.11, a dedicated server reads its settings file (see Where the files lie) when it starts, and players on someone else's server, LAN guests included, see only their own client settings.

**Operators and permissions (v0.11)**

From v0.11 the server settings can be changed on any server while it runs, by every player the server allows, in the settings screen or by command. Both ways go through the same check on the server.

- **A permission per setting:** each server setting has its own permission, and the server checks it for every change, whichever way the change comes in. Without a permission mod, operators (permission level 2) have it, and so does the owner of a singleplayer or LAN game, also with cheats off. A permission mod can grant or deny each one separately; on NeoForge this goes through NeoForge's permission API. In the settings screen, a setting the player may not change shows a lock in place of its reset button, its control is inactive, and the description panel names the permission it needs.
- **Command:** `/scoreline settings get <key>` and `/scoreline settings set <key> <value>`. The keys and allowed values are those of the setting definitions, so the configuration reference also documents the command. Minecraft sends each player only the commands they may use, so a player without any of the permissions does not see it.
- **Settings screen:** when the screen opens in a world whose server announces this feature in its protocol version, the client asks for the server settings. The server answers with the settings this player may change and their current values; the Server tab shows exactly those, and without an answer there is no Server tab. The host of a singleplayer or LAN game uses the same way, which replaces the one from v0.4.
- **A change:** the server checks the permission and the allowed values, applies the change, saves it and answers with the result. If the change is refused or the file cannot be written, the old value stays, and the screen shows the reason and puts the old value back. A change of the refresh interval or of the stat modes sends every player with Scoreline a new hello, as in v0.4.
- **Log:** the server logs every change with the player's name, the key, and the old and new value.

**Client settings**

| Setting | Since | Default | Notes |
| --- | --- | --- | --- |
| Time format | v0.4 | Labeled | Labeled (`01 h 30 m 00 s`), digital (`01:30:00`) or decimal (`1.50 h`, as vanilla's statistics screen) for time stats (see TAB view) |
| Stat columns | v0.5 | Playtime, deaths, none, none, none, none | One setting holding the six columns in order, stored in the file as one list of stat IDs, an empty ID for a column that shows nothing; in the General tab as a group (see The settings screen). Each column is a button that opens the stat picker (described under Graph screen) and has its own reset to its default. The buttons work only in a world, singleplayer or on a server, and say so in their tooltip otherwise: the game knows its items' properties, which the picker's icons and list need, only from then on. Picking a stat another column already shows swaps the two columns, so the order is changed by picking; resetting a column to its default swaps the same way, so two columns never show the same stat. From v0.6, on a server with Scoreline, a column whose stat neither the game nor that server knows, for example one of a mod the server lacks, has its button's text in yellow, with a tooltip saying that the column is left out on this server; it shows the stat's ID, as nothing else names it. Without the stats of a server with Scoreline nothing is marked, as nothing can be known; decided in v0.6: one marker that is never wrong rather than a second one for "not known yet". Reading the file keeps a stat named twice in the first column and clears the later one, with a warning; a shorter list is filled with empty columns, and a longer one is cut after six, with a warning. From v0.7 only stats the server allows are offered |
| Column header style | v0.5 | Icon, name and type | Name and type, or icon and type, for per-item, per-block and per-mob columns (see TAB view, v0.5); in the General tab |
| Stat columns of a server or world | v0.7 | The preference | The columns that differ from the stat columns above; see Stat columns per server or world |
| Who can see my stats | v0.7 | Server default | Server default, everyone, teammates or nobody (see Who sees a player's stats under Privacy). Stored on the server, so each server has its own |
| Allowed players | v0.10 | none | Up to 100 players who see the stats even when the choice above leaves them out. Stored on the server |
| Tile cache size | v0.8 | 128 MB | 32 to 512 MB |
| Remembered graph state | v0.9 | none | Last stat, range, selected and hidden players per server or world, in the same files as its stat columns; not shown in the settings screen |
| Delete my history | v0.10 | — | A button, not a stored value. Asks for confirmation, then sends the same request as the command; the server enforces it |

Saved to `config/scoreline-client.json`; from v0.7 to the files under Where the files lie.

**Server settings**

| Setting | Since | Default | Notes |
| --- | --- | --- | --- |
| Refresh interval | v0.4 | 1,000 ms | How often clients may refresh while TAB is held; 50 ms to 60 s, in steps of 50 ms. Stats change at most once per game tick (50 ms) and the client checks once per tick, so a shorter interval or a finer step would change nothing. The limits only rule out values that cannot work: whether the server handles the chosen interval for its number of players is the admin's call. Clients before v0.4 read whole seconds, so they ask at most once a second |
| Request burst | v0.4 | 5 | Requests one player may send in a row before the refill limits them; 1 to 20. A larger burst forgives more extra requests (TAB pressed again and again) but lets a modified client send more at once; the refill, which follows the refresh interval, still bounds the rate over time |
| Default stat mode | v0.7 | Coarse for others | Applies to every stat without an override |
| Mode overrides | v0.7 | none | A mode for a single stat or a whole category, for example everything under "picked up" or every API stat of one mod (the part of its ID before the colon or the first dot) |
| History retention per level | v0.8 | 48 hours, 90 days, forever | Minutes, hours, days; ranges under History recording |
| Graph access | v0.10 | Everyone | Everyone, operators only, or nobody |
| Deletion list path | v0.10 | `scoreline/deletions.dat` in the server root | Must lie outside the world folder; see Deletion and backups under Privacy |

Saved to `config/scoreline-server.json`; from v0.7 to the files under Where the files lie.

v0.1 to v0.3 have no settings: the columns, the refresh interval and the request burst are fixed. The stat modes below arrive in v0.7.

| Stat mode | Behaviour |
| --- | --- |
| Off | Not sent; from v0.8 not recorded |
| Private | Each player sees only their own values |
| Teammates | Others see only the values of players in their own team; in graphs at most hourly detail |
| Opt-in | Visible to others only for players who chose an audience themselves or, from v0.10, listed the requester under Allowed players |
| Coarse for others | Visible; in graphs others get at most hourly detail (enforced from v0.10). Same as Open in the TAB list |
| Open | Fully visible |

**The settings layers**

- `ClientSettings` holds every client setting: the stat columns (one setting holding all six) and their header style, the tile cache size, and, per server or world, the columns that differ (from v0.7) and what the graph screen remembers.
- Offers one getter and one setter that take a setting's definition, and an overload of that setter for several changes, which saves them together.
- The settings screen, the TAB view, the graph screen and any future view use only this class.
- The TAB view reads the columns each time it is shown and requests their stats at once, so new columns show the next time TAB is held. No change listener is needed: the TAB list cannot be shown while the settings screen is open (decided in v0.5).
- The server side has the same kind of layer, `ServerSettings`, for the refresh interval, the request burst, stat modes and retention.

Editing the JSON file by hand while the game runs is not picked up until restart, and the next change made in the settings screen overwrites it.

## Stats API (v0.6, combined stats in v0.13)

Other mods can add their own stats, which then appear in the stat picker, the TAB columns and later the graphs like any vanilla stat.

**When a mod needs it**

Stats that a mod registers in Minecraft's normal statistics system appear automatically: its general stats, the stats of its items, blocks and mobs, and those of a stat type of its own that counts items, blocks or mobs ("Times Enchanted"), below the item or mob they count. A stat type that counts something else has no tab to stand in, so the picker leaves it out; its stats still work as a column when their ID is written into the config file.

| The mod | Use |
| --- | --- |
| Is on the server and the clients, and counts something | Minecraft's statistics |
| Is only on the server | The API. A stat it registered in Minecraft's system would be missing on the clients, and NeoForge would refuse them |
| Keeps the value itself, such as a money balance | The API |

**A provider** is one class per mod that returns the list of its stat definitions. Scoreline asks for the list at every server start, so a mod can build it from its own config, for example one stat per quest line. Decided in v0.6: a list per mod rather than a class per stat, because ten stats would need ten classes and registrations, and a list from a config would not be possible.

**A stat definition**

| Field | Required | Meaning |
| --- | --- | --- |
| ID | Yes | For example `questmod:quests_completed`. The part before the colon is the mod's ID; it names the mod in the stat picker |
| Name | Yes, unless the stat is about something | Translation key. Built from the ID in Minecraft's pattern, `stat.<namespace>.<path>` (`stat.questmod.quests_completed`), or chosen by the mod |
| Type | Only for a stat about something | Translation key of what is measured ("Times Sold"), built as `stat_type.<namespace>.<path>` or chosen by the mod. Also for general stats that measure the same of several things: "Wizards: Reputation", "Knights: Reputation" |
| Kind | Yes | Counter (only rises) or gauge (goes up and down) |
| Value function | Yes | Returns the stat's value for an online player, called on the server |
| Format | No, plain number | A form plus options, see below |
| About | No | An item, block or mob, a tag of them, or every one of them, see below |
| Icon | No | An item. A stat about an item or block shows that one |

Definitions are made with a builder, so a later version can add an optional field without breaking mods that were compiled before. There is no description: the stat picker would be the only place to show it (decided in v0.6).

**What a stat is about** decides where the stat picker lists it:

| About | Place in the stat picker |
| --- | --- |
| Nothing | General |
| An item or block | Items, below that item or block |
| A mob | Mobs, below that mob |

- The stat takes its name and icon from the item, block or mob, so the mod gives only the type, as with Minecraft's own stats.
- A tag (`ItemTags.PICKAXES`) or every item stands for one stat per item, not for a total; a total over all pickaxes is a general stat, or from v0.13 a tag total that players pick themselves (see Combined stats). The value function then also gets the item.
- Decided in v0.6: the mod says what the stat is about rather than naming a tab, because a stat in the Items tab needs an item to stand under.

**Formats**

- Forms: plain number, number with decimals, time, distance. A time counts ticks and a distance centimetres, as Minecraft's own stats do; the player's time format decides how a time is written, and a distance is written in centimetres, metres or kilometres by its size.
- Options: a unit, for plain numbers and decimals; decimal places.
- A unit is a translatable text with the number's place in it, exactly one `%s`: `$%s`, `%s €`, `%s coins`. So the translator decides on the side and the space, which differ between languages (`$3`, but `3 €`). `%%` writes a percent sign, as in Minecraft's language files. Its key is built as `unit.<namespace>.<path>` or chosen by the mod.
- A unit text without exactly one `%s`, or over its maximum length, counts as missing, with a warning in the log. A client without a usable text, its own translation included, shows the number alone.
- A form the client does not know, from a newer server, is shown as a plain number.
- Decided in v0.6: no time unit. Every one of Minecraft's time stats counts ticks, so a mod that measures seconds or milliseconds converts them itself. A unit can be added later without breaking any mod; once released, it could not be taken away.
- Formatting code of the providing mod on the client, for example `3 g 20 s` in place of `320 coins`, is left out until a mod needs it (decided in v0.6): it can be added without breaking any mod, while it would need a second registration and run while the list is drawn.

**Values**

- Values are whole numbers (`long`). Decimal values are stored scaled. A constant of the API means "no value" (see No value).
- The value function gets the `ServerPlayer`, always one who is online, and runs on the server thread, also from v0.11 on. It must answer at once, without reading files or a database: until v0.11 it runs again for every player who asks for the stat, not once per refresh interval.
- Scoreline asks providers for values; providers do not push changes.

**Rules**

- The server finds every stat through one lookup, whether it comes from Minecraft or a mod. Vanilla statistics are wrapped for it, each when it is first asked for. The wrapper declares `time_since_death` and `time_since_rest` as gauges, because Minecraft sets them back to 0 on death and after sleeping. The other vanilla statistics are counters.
- If two stats have the same ID, the first stays, and Minecraft's comes before any mod's; a log warning names the mod whose stat is left out.
- A value function that throws an error switches off its definition until the server restarts, with one log warning naming the stat and its mod. Its column stays and shows "–". The mod's other stats keep working. If the provider fails to return its list, all its stats are left out, with a warning. From v0.8 a stat that is switched off leaves the recorded set and gets a "recording stopped" marker.
- A stat whose values for all players take longer than 5 ms, a tenth of a tick, is named in the log once. It stays on, because a single slow moment can have other causes.
- Registration uses Java's `ServiceLoader`; a plain `register(...)` method is the fallback if that proves unreliable across loaders.
- A mod only compiles against the API jar and never ships it: the classes come from the Scoreline jar on the server, so there is one copy of them. Without Scoreline nothing looks for the provider, so the mod works unchanged; for that, only the provider may use API classes.
- The API is marked experimental from v0.6 until v1.0 and follows semantic versioning after that.

**Combined stats (v0.13)**

Some stats are made from others: both diamond ores mined together, or diamonds mined per hour played. A value function can already compute them, but Scoreline then sees only the result. It cannot apply the inputs' stat modes, so a ratio could reveal a Private stat, and it cannot rebuild the stat's history from the inputs. Combined stats name their inputs, so Scoreline can do both.

| Way | Who | How |
| --- | --- | --- |
| Tag total | Players, in the stat picker's Tags tab | One type over every member of a tag, for example Times Mined over `#c:ores/diamond` |
| Sum | Mods, through the API | A list of stat IDs, added up |
| Formula | Mods, through the API | An expression of stats and constants with +, −, × and ÷, built from typed API objects; no text is parsed |
| Declared inputs | Mods, through the API | A value function whose definition lists the stats it reads; it gets a reader that returns only those |

- **One lookup:** a combined stat has an ID like any other, and the server finds it through the same lookup and adds it up there. A tag total's ID names the type and the tag, for example `minecraft.mined:#c.ores/diamond`; `#` cannot occur in a registry name, so it never matches an item's stat. The exact format is fixed in v0.13's plan. An older server ignores such an ID, and the client sends tag totals only to a server whose protocol version answers them (see Mixed mod versions).
- **Kind:** Scoreline works it out, and the mod does not declare it: a sum of counters, and a tag total over a counter type, is a counter; everything else is a gauge, because a ratio or a sum with a gauge in it can go down.
- **Modes:** a combined stat takes the strictest of its own mode and its inputs' modes. If the requester may not see an input, the stat shows "–" for them, not a total of the inputs they may see, which would be too low without saying so.
- **No value:** an input without a value, or a division by zero, gives no value.
- **Inputs** are stats of the lookup other than combined stats, so no cycle can form. An input that is missing at server start switches the definition off with one warning, as a failing value function does.
- **Tag members** are taken from the server's tags each time, so a `/reload` that changes a tag changes the total. "Times Mined" uses the block tag; the item types use the item tag of the same name, and Times Killed and Killed By the mob tag. A tag offers a type only if every member has it, so a tag with Fire in it offers only Times Mined.
- **Only tags with a name** are offered, so the picker never shows a bare tag ID, and technical tags such as `minecraft:mineable/pickaxe` stay out. The name is the translation of the tag's key (`tag.block.c.ores.diamond` → "Diamond Ores"). Checked in 26.3: vanilla names none of its 585 item, block and mob tags; NeoForge names 417 of its convention (`c:`) tags, among them `c:ores/diamond`, which holds both diamond ores. A tag of a mod that is only on the server has its name sent in the hello, in the player's language, as API stat names are; these names count against the hello's limits.
- **History** (see Open points): a sum of counters can be rebuilt exactly from its inputs' tiles, earlier history included. A formula, or a sum with a gauge in it, can be rebuilt only at its points, not its minimum and maximum between them. Whether combined stats are recorded, rebuilt from their inputs, or some of each is decided with v0.13's plan, when the graphs exist.
- **Not included:** formulas that players write themselves, which would need an editor, storage and their own payloads; and a way for a mod's other code, such as a command, to read stats as a given player would see them, which would put API classes outside the provider (see Rules).
- Decided in v0.13: the way a value is made is its own choice of the definition, not a kind or a format, because a ratio is still a counter or gauge and still needs a format. Tag totals and the mods' combined stats are one feature, because they share the lookup, the modes and the history.

## History recording and storage (v0.8 part 2)

The server records every stat's value over time at four levels of detail, so a graph of any time range needs only a few hundred points per player.

**The problem**

- Minecraft stores only running totals ("played 4,312,800 ticks"), not when anything happened. History must be recorded by the mod and cannot be rebuilt afterwards.
- Data grows with players × recorded stats × snapshots. All estimates assume the worst case: all 50 players always online and active, for years.
- "All stats" means about 75 general stats plus one stat per item, block or mob in each category (mined, crafted, used, broken, picked up, dropped, killed, killed by): over 10,000 in vanilla, tens of thousands in a large modpack.
- Storing full values hourly for only the general stats would already be about 280 MB per year (50 × 80 × 24 × 365 values of 8 bytes).
- The graph must show the whole server lifetime for all players at once and still feel instant. A graph about 500 pixels wide can show about 500 points per line, however much data exists.

**Design ideas and where they come from**

| Idea | Source | How Scoreline uses it |
| --- | --- | --- |
| Compress each value using the values before it | [Gorilla](http://www.vldb.org/pvldb/vol8/p1816-teller.pdf) reports a 10x smaller footprint from delta-of-delta timestamps and XOR'd values | Stats are whole numbers that only count up, the easiest case: store the difference to the previous value. Regular snapshot times cost almost nothing |
| Recent data matters more than old data; aggregates matter more than single points | Gorilla | Fine levels have a limited retention; coarse levels are kept |
| Send and store only what the pixels can show | [M4](http://www.vldb.org/pvldb/vol7/p797-jugel.pdf): per pixel column keep minimum, maximum, first and last value; up to 100x less data with an identical line chart | Levels of detail. For counters, first = minimum and last = maximum, so one value per time span is enough. Gauges need minimum, maximum and last |
| Several resolutions of the same data, each with its own retention | RRDtool | Minutes, hours, days, months, written side by side |
| Store names once, values by column, and only append | *Designing Data-Intensive Applications* (Kleppmann) | Stat ID dictionary, files organized by stat, append-only log |
| Buffer writes, append sequentially, restructure in the background | [LSM-tree](https://link.springer.com/article/10.1007/s002360050048) | Memory buffer, log file, background packing into tiles |
| Give each block its own reference value, so it can be read without any other block | [Compressing Relations and Indexes](https://minds.wisc.edu/items/121f3d51-f581-4a2d-901d-fb85f798043e) ("frame of reference"); Gorilla's blocks are decoded on their own | Each tile stores a start value per stat, then differences |
| A running total has a start time; a value that existed before recording began counts no gain | [OpenTelemetry metrics data model](https://opentelemetry.io/docs/specs/otel/metrics/data-model/) | One baseline per player; "unknown start" for values that already existed |
| Dependencies between resolutions and per-resolution retention do not mix well | [Thanos](https://github.com/thanos-io/thanos/blob/main/docs/components/compact.md), where users report lost data when one resolution's retention removes what another still needs | No tile ever needs another tile to be decoded |

**Levels, points and tiles**

- A **level** is a resolution: the minute level holds one point per minute, the hour level one point per hour, and so on.
- A **point** holds what one such span ended with: the value of every stat that changed in it (for gauges: minimum, maximum and last value).
- A **tile** is the file that holds one level's points for a fixed span, for one player. It is the unit that is stored, deleted and sent. There is no second copy: a graph response is the requested stat's part of the tile, in the same encoding.

| Level | One point per | One tile covers | Default retention | Allowed range |
| --- | --- | --- | --- | --- |
| Minutes | Minute | One day | 48 hours | 0 (off) to 720 hours (30 days) |
| Hours | Hour | One month | 90 days | Up to 1,825 days (5 years); never shorter than the minutes retention |
| Days | Day | One year | Forever | Optional limit; older history then has month points only |
| Months | Month | One year | Forever | Fixed |

- The same hour of play is stored at every level: as up to 60 minute points, as one hour point, and as part of one day and one month point. This overlap is intended. It is what lets a fine level expire without touching a coarse one.
- Each span fits into the next: hours into days, days into months, months into years. A week level was considered and left out: weeks cross month and year borders, and they would only help views of about 2 to 10 years. It can be added later, because week points can be built exactly from day points.
- A retention is a minimum. Whole tiles are deleted, so up to one tile span more stays on disk: one day for minutes, one month for hours.

**How the levels are filled: all at once, never recomputed**

1. Each minute, a snapshot delivers the stats that changed for the online players (how it finds them: see Change tracking under Server performance).
2. That one snapshot updates all four levels at the same moment: it becomes a point of the minute level, and it updates the open point of the other three levels (the current hour, day and month) for each changed stat.
3. When a point's span ends, the point is closed: it is appended to its level's open tile and never changes again.
4. When a tile's span ends, the tile is packed into its final form, once. After that it is only read, and deleted as a whole when its retention ends.

At any moment a player has one open point per level (none at the minute level, where every snapshot is already a closed point) and one open tile per level. Everything older is final.

What follows from this:

- No level is ever calculated from another one. There is no job that turns minutes into hours or hours into days.
- Expired minute or hour data is removed by deleting whole tiles. A tile is deleted when its whole span is older than the retention (at the defaults, minute data is up to 3 days old and hour data up to about 4 months). The coarser levels already hold that period, so nothing is lost and nothing is rewritten.
- The levels are independent. With the minute level switched off, the other three fill exactly the same way.
- If minute snapshots are skipped under overload, the next snapshot carries the full totals, so the hour, day and month values stay correct.
- Lowering a retention deletes older data for good. The config comment says so, and also that a retention is a minimum.

**What is recorded**

- All stats except those whose mode is Off (single stats or whole categories).
- Only changes: a stat that did not change since the last snapshot is not written.
- Snapshots every minute for online players, plus a final one at logout.

**Where a player's history starts (baseline)**

- A player's history starts at their first join with the mod installed. This moment is the player's baseline time.
- From the baseline time on, a counter without an entry is 0. No zero values are written, so a new player costs a few dozen bytes, not one entry per stat. Minecraft's own stats files work the same way.
- A counter that is already above 0 at the baseline (the mod was installed on an existing server) is recorded with its value and marked "unknown start": the value is known, but not when it was earned, so no gain is counted for it.
- Gauges are always recorded at the baseline, including the value 0.
- The baseline is taken at join, before the first minute snapshot, so the first minute of play counts as gain.
- A missing entry has two meanings that are kept apart: before a stat's first entry it means 0, after that it means "unchanged since the last entry".

**The recorded set**

- "No entry means 0" is only true for stats that were being recorded. The server therefore keeps track of the recorded set: the IDs and kinds of all recorded stats.
- The sorted list is hashed (SHA-256). Each set is stored once per server under its hash, and a player's state file stores only the hash.
- The set changes when a stat mode changes, an API stat is added or switched off, a mod is added or removed, or an update renames a stat ID.
- After a change, the old and the new list are compared, for online players at once and for everyone else at their next join:
  - A stat that is new in the set and above 0 is recorded with "unknown start"; no gain is counted.
  - A stat that is new in the set and 0 gets no entry.
  - A stat that left the set gets a "recording stopped" marker.

**Encoding**

- Each tile stores a start value for every stat that appears in it. After that, values are stored as the difference to the previous value, in a variable-length number format. Playtime rising by the same amount each hour becomes the same small number repeated.
- A tile can therefore be read without any other tile. Nothing is ever added up across the history.
- The months tile is a full key frame: it stores a start value for every stat of the player that is not 0, whether it changed that year or not. A stat without entries in a finer tile did not change in that period, and its value is found in the months tile of the same year.
- A stat that did not change costs nothing. In one hour a player changes a few dozen to a few hundred stats, in one minute about 20 to 50.
- Each stored change takes about 2 to 3 bytes instead of 8 or more.
- Stat IDs such as `minecraft.mined:minecraft.diamond_ore` are stored once in a dictionary and referenced by a small number.
- Counters store one value per time span. Gauges store minimum, maximum and last value.
- This is Scoreline's own compact binary format. It replaces the earlier choice between JSON and compressed NBT, which cannot express these encodings.

**File layout**

- One folder per player (by UUID), one file per tile. A graph reads only the players, tiles and stat it shows, and deleting a player's history means deleting a folder.
- A **finished tile** is organized by stat: a start value, then the differences. It is written once, to a temporary file that is then renamed.
- An **open tile** is an append-only file in time order: each closed point is added at its end. When the tile's span ends, it is packed into the finished form and the open file is deleted. The key frame of a months tile is written when the tile is opened, from the state file.
- **Open points** are in no tile. They are the marks in the state file, held in memory while the player is online.
- Each player folder holds one small **state file**: the baseline time, the hash of the recorded set, the time of the last recording, and for every stat that is not 0 its last value and three marks: whether it changed in the open hour, day and month. Gauges also store the minimum and maximum per open point. An open point is exactly this: the marked stats with their last values. The time of the last recording says which hour, day and month the marks belong to. The file is the only place where "no entry means 0" is decided. It is rewritten at the end of every hour for online players, at logout and at server stop.
- **The log** is one append-only file for the whole server. Every snapshot is written there first, one entry per player: time, player, kind (minute snapshot, baseline, logout snapshot, change of the recorded set) and the changed stats with their values. The history thread then applies the entry: it updates the last values and marks, and appends the minute point to the minutes open tile.
- The log exists only for crashes. After each hourly rewrite of the state files, a new log file is started and the old one is deleted. It therefore never holds more than about one hour, also when the minute level is off.
- After a crash, the log entries newer than a player's state file are applied again. A point that already reached an open tile is recognised by its time and not added twice.
- For offline players nothing is held in memory. A point or tile whose span ended while the player was offline is closed or packed when it is next needed: at the player's next join, before the stats are compared, or after the next request for that tile. The values cannot have changed in between, so the result is the same.
- A request never waits for closing or packing. It is answered from the open tile and the marks as they are; the history thread tidies up afterwards.
- There is no separate baseline file. The baseline values are the start values in each level's first tile, marked "unknown start". The months tiles are never deleted, so they survive retention.
- The recorded sets are stored once per server, outside the player folders.
- All storage sits behind the `HistoryStore` interface, so the layout can change later.

| Layout considered | Decision | Reason |
| --- | --- | --- |
| One file per month for all players | Rejected | A graph for 3 players would read everyone's data; slow on large servers |
| One folder per player, files per level and period | Chosen | Reads only what a graph needs; scales; easy deletion |
| A database such as SQLite | Not now | Needs native libraries, which complicates multi-loader builds. Possible later behind `HistoryStore` |

**Review of levels and tiles (v0.14)**

v0.8 builds the layout above: four calendar levels and large tiles, about 7 files per active player. A finer design was worked out and is deferred until real servers have produced data, because every size in this section is an estimate. What the layout above lacks is quality, not correctness: the steps between levels are uneven (factors of 60, 24 and 30), and a day tile is loaded for a whole year at once.

| Candidate | What changes | Gain | Cost |
| --- | --- | --- | --- |
| Levels that fit into each other | For example 1 minute, 15 minutes, 4 hours, 3 days, 48 days: a factor of about 16 between levels | Even steps when zooming; no calendar rules; the finest level kept forever can be coarser than a day, which slows the growth | One more level; points no longer sit on calendar days |
| Small tiles | A tile covers one point of the level above, or a fixed number of them. Levels and tiles then form a tree: a coarse point is replaced by the tile below it | A view loads only what it shows; retention keeps less beyond its limit | Start values take a larger share of the data; needs the next row |
| Many tiles per file | One file per fixed time span, or a new file when the old one is full, with a lookup table inside the server | The file count stays low with small tiles, and can follow a player's activity | File and tile are no longer the same unit |

Rejected for the review: tiles with a fixed size and a flexible time span that the client sees. The client could no longer name a tile by its time, and tile borders would differ per player.

What v0.8 and v0.9 do so that the change stays cheap:

- The levels are defined in one place: how a moment maps to a point and to a tile, and the retention. No other code names a level by its calendar unit.
- A new level's span must be a multiple of an existing one, so recorded data converts exactly: 15 minutes from minute points, 4 hours from hour points, 3 and 48 days from day points. Spans such as 16 or 256 minutes do not qualify.
- The debug command measures per level: changes per point, bytes per player and day, file count and response sizes. From stored minute data it also calculates what another set of levels would have cost.

**Size estimate (worst case: 50 players always online and active)**

| Level | At default retention | At maximum retention | Basis |
| --- | --- | --- | --- |
| Minutes | 9 to 22 MB, constant (48 hours) | 135 to 330 MB (30 days) | 50 players × 2,880 minutes × 20 to 50 changes × about 3 bytes |
| Hours | 25 to 100 MB, constant (90 days) | 0.5 to 2 GB (5 years) | 100 to 400 MB per year: 50 players × 8,760 hours × a few dozen to a few hundred changes |
| Days | 30 to 100 MB per year | Same, or bounded by an optional limit | A very active player changes many hundreds of stats per day |
| Months | Up to about 5 MB per year | Always kept | 50 players × 12 months × one to two thousand changes |
| Log | Under 1 MB, constant | Same | 50 players × 60 minutes × 20 to 50 changes; cut every hour |

With default settings, total storage stays in the low hundreds of MB after years. On larger servers the cost grows linearly with players: the 48-hour minute window for 1,000 always-online players would be about 200 to 450 MB.

The table does not include the start values. They add an estimated 1 to 4% to the minute, hour and day levels and 10 to 25% to the smallest level, months. The key frame in the months tile adds about 2 to 12 KB per player and year.

The constant figures for minutes and hours are for the retention itself. Because whole tiles are deleted, up to one tile span more is on disk: at the defaults up to 1.5 times the minutes figure and about 1.33 times the hours figure.

On large servers where many players join only once, the number of files per player matters more than their content. That belongs to the later work on larger servers.

These figures are rough estimates and should be checked against real data during development.

## Graph data protocol (v0.8 part 3, completed in v0.9)

Graph data travels as fixed tiles that both sides cache, so panning and zooming within loaded data needs no network at all.

**The problem**

- A graph response is far larger than a TAB response, and Minecraft limits the size of a single payload.
- The view must cover the whole server lifetime for all 50 players, allow selecting players for detail, and react instantly to zooming, panning and range changes.

**Design ideas and where they come from**

| Idea | Source | How Scoreline uses it |
| --- | --- | --- |
| Half a second of extra delay already reduces how much people explore; panning is more sensitive to delay than zooming | [Liu and Heer, 2014](https://idl.uw.edu/papers/latency) | Target well under 500 ms; sideways neighbours are prefetched before finer levels |
| Cut data into fixed tiles per zoom level and fetch tiles ahead of the user, predicted from recent movement | [ForeCache](http://dx.doi.org/10.1145/2882903.2882919), which measured large latency gains over systems without prefetching | Fixed tiles, client cache, simple prefetch rules instead of a full prediction engine |
| Overview first, zoom and filter, then details on demand | Shneiderman's visualization rule | The overview tiles for the whole lifetime load first; fine tiles only for selected players |
| A response never needs more points than the graph has pixels | [M4](http://www.vldb.org/pvldb/vol7/p797-jugel.pdf) | The level is chosen so a view holds a few hundred points per line |

| Request style considered | Decision | Reason |
| --- | --- | --- |
| "Give me exactly this range", reduced on the server to about 500 points | Rejected | Smallest response, but every zoom or pan step is a new, unique request; nothing can be reused |
| Fixed tiles | Chosen | Cacheable on both sides, matches the files on disk, hover needs no request |

**Tiles**

- A tile is the same unit as on disk: one level's points for a fixed span (a day of minutes, a month of hours, a year of days or months; see the table under History recording and storage).
- A request names one stat, one or more tiles, and either a list of players or "all players".
- A tile is named by its level number and its index on that level's time grid, never by a calendar unit. The protocol version changes when the set of levels changes.
- A finished tile never changes and is cached for the session.
- No tile covers the whole lifetime. Such a tile would never be finished, could never be cached for good, and would grow without limit. The lifetime overview is made of the day or month tiles of every year: day tiles while the server is up to about two years old, month tiles after that. Every closed year is final; only the current year stays open.
- Every tile carries its start values (see Encoding), so the client draws it without any other tile.
- Largest expected responses: about 150 KB (a minute tile for 50 players), about 110 KB (lifetime overview of two years at the day level for 50 players).

**Making it feel instant** (target: well under 500 ms for every interaction)

1. **Overview first:** opening the screen sends one request for the overview tiles of the whole lifetime together with the tiles of the remembered range, at the level that range needs and for the remembered selected players. The overview strip and the graph both show full detail from the first response. On a first visit with nothing remembered, the default range (30 days) and the viewing player are used.
2. **Coarse, then sharp:** on zoom, the client stretches the data it has and swaps in the finer tile when it arrives.
3. **Fine detail for selected players only:** the overview loads coarse tiles for everyone; hour and minute tiles are requested only for selected players.
4. **Prefetching:** panning loads the next tile in that direction; resting on an area loads the next finer level. Sideways neighbours come first.
5. **Live edge:** for the current, unfinished tile, the client says which point it has and receives only newer points.
6. **Request order:** visible tiles first, then prefetching. Responses for views already left are cached but trigger no redraw.
7. **Debounce:** while dragging, the client waits for a pause of 150 ms before requesting. This is an internal value, tuned during testing.

v0.8 delivers the tiles, the client cache, overview first, coarse-then-sharp and the live edge. v0.9 adds fine detail for selected players, prefetching and the remembered state.

**Limits**

- The server gives each player a request budget that refills over time, so opening the screen is not blocked.
- The client cache has a memory cap of 128 MB by default (adjustable from 32 to 512 MB) and drops the least recently used tiles first. Tiles on screen are never dropped, and the cache is cleared when the player leaves the server. A heavy session needs about 30 MB.
- Hover details need no request; all values are already on the client.
- In the vanilla 26.3 code, a custom payload may be at most 1,048,576 bytes to the client and 32,767 bytes to the server. Whether NeoForge and Fabric apply these limits unchanged is an open check.
- A response has a byte budget well below the limit to the client. A larger response is sent as several payloads, split by player. The budget's value is set once the limit is verified.
- Splitting tiles by time does not bound a response, because its size also grows with the number of players. The byte budget does.
- "All players" in a request avoids a long player list, which would otherwise reach the limit to the server at about 2,000 players.

## Graph screen (v0.8 part 1, completed in v0.9)

The graph takes about three quarters of the screen width and nearly all of its height; every other element is kept small around it. The screen uses vanilla-style controls only.

**Where the graph's data comes from**

The screen gets its data through one interface in `common`'s client code and does not know what is behind it. In part 1 of v0.8 that is a generator; from part 3 on it is the client cache with the tile protocol. The interface is made for the real data from the start:

- **It is asked for tiles,** named by stat, players, level number and index, as in the protocol (see Tiles). The screen works out which tiles its view needs. A request for a free time range would have to be redesigned for the cache.
- **Answers come later.** The screen draws what it has and is told when a tile arrives.
- **A tile that is not there says why:** still loading, no data, or not allowed (graph access, stat modes). The screen shows the three differently.
- **An unfinished tile grows;** a finished one never changes.
- **A tile holds decoded points and their meaning:** start values, counter or gauge, and the markers of Data correctness ("unknown start", decrease, "recording stopped", "changed while not recorded"). How a tile is encoded, stored, sent and cached stays behind the interface.

The generator makes years of history for 50 players from a seed, so the same seed always gives the same data. It also makes the awkward cases: gaps, decreases, unknown starts, players who join late, gauges, and answers that come late or not at all. It stays after part 3 for benchmarks, screenshots and trying the screen by hand; unit tests of exact values use a few handwritten points instead. It is never part of the released jar, and while it feeds the screen, the screen says "Generated data", so a screenshot is never taken for real values.

Decided in December 2026: the screen before the recording, and generated data rather than a simple first recording or a test format on the network. Both would be temporary code, and a simple recording would leave files to convert.

**Layout**

![Graph screen layout: the graph takes most of the screen; controls stay small around it](images/graph-screen-layout.svg)

The sketch shows proportions and placement only; the final look follows vanilla Minecraft screens.

| Element | Place | Behaviour |
| --- | --- | --- |
| Stat button | Top row, left | Shows the current stat; opens the stat picker |
| Range buttons | Top row, aligned to the right edge | 12h, 24h, 48h, 7d, 30d, 1y, All, Custom |
| Graph | Centre | One line per player; scroll zooms at the mouse position, drag pans; the value axis uses the stat's format and rescales to what is visible |
| Overview strip | Slim band under the graph | Whole server lifetime; a draggable, resizable window marks the visible range |
| Player list | Narrow panel on the right, collapsible | All players sorted by current value, with a search field |

**Ranges**

- Any manual change (overview strip, zoom, pan) switches to Custom and stores that range.
- Clicking a preset and then Custom restores the stored range.

**Lines**

- All players start as thin grey lines.
- Selected players get a colour and a thicker line, up to about eight at once. The viewing player is selected by default.
- Fine detail (hours, minutes) is loaded only for selected players.
- A player can be hidden from the player list (v0.9). A hidden player is neither requested nor drawn and is not counted by "Top 5". The list shows hidden players dimmed at the bottom, so they can be shown again.

**Selecting players**

- Click a name in the player list to select or deselect; selected players move to the top.
- Click in the graph to select the nearest line; if several are close, a small list of those players appears.
- "Top 5" selects the current leaders; "Clear" deselects everyone except the viewing player.
- At the limit, a hint asks to deselect someone first; nobody is replaced silently.

**Hover**

- A vertical marker follows the mouse. The hover box shows the time span and, for each selected player, the total and the gain within that span.
- For grey lines, the box lists all players whose lines are near the mouse, closest first, and highlights them together ("+12 more" when there are many).
- Hovering a name in the player list highlights exactly that player's line.

**Remembered per server (client side)**

- Last stat, last range including the custom one, the selected players and the hidden players.

**Opening**

- A key binding (changeable in the controls menu) and the `/scoreline` command.

**Stat picker (built in v0.5, shared with the TAB settings)**

- A separate screen in the style of the vanilla statistics screen, opened from a column button in the settings screen and, from v0.8, from the graph screen's stat button.
- **Tabs and items:** the screen has the settings screen's frame (tab bar, search field with its clear button, list, footer) and three tabs: General, Items and Mobs, named as in the vanilla statistics screen. General has one row per stat. Items and Mobs have one row per item, block or mob, sorted by name, which a click opens to show its stats below it ("Times Mined", "Times Crafted"), indented and with the type's icon from the vanilla statistics screen (a mob's types have none there); all are closed at first, except the one with the edited column's stat, on whose tab the picker opens, scrolled to it. An item with a single stat is one row with name and type ("Fire: Times Mined"). A heading shows the icon all its stats share, otherwise none, and a stat below it shows its own icon only where it differs from the heading's: a mob's heading has none, as Minecraft's "Killed" has no icon, so one mod's stat with an icon of its own, such as a bow on "Times Hunted", stays on its own row and does not stand for every mob (decided in v0.6). From v0.6 the API stats stand where what they are about belongs (see Stats API), so there is no tab for mods: it would leave open where a mod's stat about an item belongs. From v0.13 a fourth tab, Tags, follows (see below). Decided in v0.5: rows that open rather than one row per stat, because the Items list would have about 8,000 rows instead of 1,800, and rather than vanilla's grid of a cell per type, because the types are written out instead of being icons to learn, and arrow keys and Enter work row by row.
- **Search:** a search field above the list filters it with a fuzzy search. A stat matches when every word of the query (split at spaces, case ignored) is found in its translated name, its translated type or its ID (which holds the registry name of its object and the mod's namespace), letter by letter in order with other letters allowed between, so "dmd ore" finds "Diamond Ore" and "diamondore" finds `diamond_ore`. Each match has a score: letters next to each other and letters that start a word score higher, gaps lower; the list shows the best score first, with the list order breaking ties. Typos with swapped letters are not matched: across thousands of stats an edit distance brings too many unrelated results. The same search filters the settings screen.
- **Types in a search:** an item opens by itself when the search fits some of its stats better than its others, and then shows only those: "diamond ore mined" opens Diamond Ore with "Times Mined" alone, "diamond ore" leaves it closed. A click on such an item first shows all its stats, the next one closes it. This follows from the scores, so it needs no list of type names and works in every language.
- **Only good matches:** the picker shows a stat only if its score is at least 70 % of the best score in all tabs. Without this limit "dia ore" finds over 1,300 items, most of them by letters scattered over their IDs; with it, 11. Each tab's title shows its number of matching items, as in the settings screen, and a tab without one says so ("No stats in this tab match"). The settings screen has no such limit, as a match in a description scores low on purpose.
- **Mods (v0.6):** a row whose stat, item, block or mob comes from a mod shows the mod's name in grey at its right end; a stat's row below an item names the mod of the stat's type. It is the same for stats from the API and from Minecraft's own system. The mod is the one whose ID is the namespace: of the stat's type, or for a general stat of the stat itself. Its name comes from the hello for API stats, otherwise from the client's mods; without either the label shows the namespace. The label takes at most a third of the row; a longer mod name scrolls, as a long stat name does. Every tab stays sorted by name, mods' stats among Minecraft's: the label tells them apart, and a search for a mod's name lists its stats together (decided in v0.6). The search also finds a stat by its mod's name, scored as low as its ID.
- **Stats in use:** for the column buttons, a bar at the left end of the row marks the stats the columns show: white for the column being edited, from v0.6 grey for every other column. A closed item, block or mob has the bar of the stats it hides, white before grey. Until v0.6 the number of the other column stood at the right end, where the mod's name is now; the narrator still reads it. Picking a stat another column shows swaps the two columns; picking the selected one changes nothing. A "Clear column" button beside Cancel empties the column, from every tab and during a search; it is inactive when the column is already empty.
- **Tags (v0.13):** one row per item, block and mob tag that has a name (see Combined stats), sorted by name and opened like an item; its rows are the types every member has, and picking one picks the tag total. A tag that exists as a block and an item tag of the same name is one row. The tag's ID counts for the search as an item's ID does. A tag total has no icon, neither in the picker nor in the TAB list, so its column header always shows name and type. A row for a tag in the shared namespace `c` shows no mod name, because `c` is not a mod. Decided in v0.13: a tab of its own rather than rows in Items, because NeoForge's convention tags alone would add about 300 rows there; named "Tags" because that is what Minecraft and the mods call them.
- Picking a row returns to the previous screen with that stat. Recently used stats are not kept: the search finds a stat as fast, and the list stays the same every time (decided in v0.5).

## Server performance (v0.8, change tracking from v0.11)

The game's main thread only copies changed numbers once a minute; all other history work runs on one background thread.

**The problem**

- A Minecraft server runs the whole game on one main thread, 20 ticks per second, which leaves 50 ms per tick for everything. Slow work there is felt by all players as lag.
- Recording touches every online player every minute, and graph requests read from disk.

**Design ideas and where they come from**

| Idea | Source | How Scoreline uses it |
| --- | --- | --- |
| Batch writes, make them sequential, restructure in the background | [LSM-tree](https://link.springer.com/article/10.1007/s002360050048) | Buffer, append-only log, background packing |
| Stay available and accept losing a little data on the write path | [Gorilla](http://www.vldb.org/pvldb/vol8/p1816-teller.pdf) | Under overload, minute snapshots are skipped instead of making the server wait |
| Give data to exactly one thread so no locks are needed | *Java Concurrency in Practice* (Goetz), thread confinement | One history thread owns all history structures and files |
| Record what changed when it changes, instead of comparing everything | Minecraft does the same to decide which stats to send to a client | Change-tracking hook, built in v0.11 |

- **Change tracking (from v0.11):** the mod notes each stat change as it happens. A snapshot touches only changed stats, so its cost depends on activity, not on the number of stats. Until then, a snapshot compares each online player's values with those of the last snapshot, on the main thread; the debug command measures what that costs. The recording only receives the changed stats and does not know how they were found, so v0.11 replaces one part. API stats are always compared, because their changes do not pass through Minecraft's stat system.
- **One history thread:** it alone encodes, updates the levels, and reads and writes files. No locks are needed.
- **Write path:** memory buffer, then append to the log file, then the open tiles and the marks. A tile is packed in the background when its span ends.
- **Overload:** the hand-over queue has a fixed size. When it is full, minute snapshots are skipped and a warning is logged. The server never waits for the disk. Because stats are running totals, a skipped minute loses only timing detail. Baselines, changes of the recorded set and logout snapshots are never skipped: they are kept in memory until the history thread has taken them.
- **Graph requests:** handled off the main thread. Finished tiles are cached in encoded form.
- **Join:** the player's stats are compared with their state file, which finds values that rose or fell while nothing was recording, and stats that are new in the recorded set. A respawn is not a join.
- **Logout and shutdown:** final values are copied before a player object disappears, and the player's state file is rewritten; on server stop the buffer is flushed and the log closed.
- **Measuring:** snapshot and write durations are logged, and a debug command shows queue size, cache size and timings. It also reports the storage figures per level that the v0.14 review needs (see Review of levels and tiles). The target is that Scoreline is invisible in tick time.
- **Profiling tools:**
  - **Java Flight Recorder (JFR):** built into the JDK, no dependency, and no code in the mod. Since Java 25, JFR can count and time chosen methods without any code in them ([JEP 520](https://openjdk.org/jeps/520), method timing), selected by class, method or annotation; the manual profiling run uses it, so the time spent inside Scoreline can be seen apart from the vanilla tick. Admins can use the same JVM option on a real server.
  - **spark:** loaded only when Minecraft is started from this project (ModDevGradle's `localRuntime`, from CurseForge through CurseMaven). It is never a dependency of the published mod. It shows tick-based profiles in the game, and it is the format in which server admins send reports. Its CurseForge file ID is a property in `gradle.properties`; an empty value starts the runs without spark, so a missing spark build never blocks a Minecraft update.
- **Storage figures (from v0.8):** sizes and counts are exact, so the simulation's correctness run checks them on every change to the history code (see Testing). The volume for 50 always-online players over a year, and the time of writing, packing and deleting files, come from a manual run.
- **Larger servers later:** snapshot work can be spread over several ticks.

## Privacy (v0.7 for the TAB list, v0.10 for history)

By default every player is visible in graphs, but other players see at most hourly detail; minute detail is shown only for a player's own data. The server enforces this limit from v0.10. In v0.8 and v0.9, whoever may see a stat also sees its minute detail, and the join notice and the release notes say so.

**The problem**

- In vanilla, a player's statistics are visible only to that player. The TAB columns already show them to everyone online.
- History adds when someone plays. Minute-level data over months shows a person's daily routine, including offline players.
- The mod exists for comparison, so hiding everything is not the answer either.

**Design ideas and where they come from**

| Principle | Source | How Scoreline uses it |
| --- | --- | --- |
| Privacy as the default: people are protected without taking action | [Privacy by Design](https://www.ietf.org/slides/slides-privacyws-privacy-by-design-the-seven-foundational-principles-00.pdf) (Cavoukian), principle 2 | The most revealing detail (minutes) is private by default |
| Positive-sum: serve the legitimate purpose and privacy together | Principle 4 | Comparison works out of the box at coarser detail |
| Visibility and transparency | Principle 6 | Join notice; players can see and change what others see |

| Default considered | Decision | Reason |
| --- | --- | --- |
| Open: everyone visible in full detail | Available to admins | Best for friend groups, least protective |
| Opt-in: nobody visible until they switch it on | Available to admins | Most protective, but graphs look empty on a fresh install |
| Open, coarse for others | Shipped default | Comparison works immediately; minute detail stays private |

**Stat modes**

The server sets one default mode and can override it per stat or category; the six modes are listed under Configuration. Stat modes, the players' own choice and the join notice ship in v0.7, before any history is recorded, because the TAB columns already show other players' stats. The limits on history detail, deletion, graph access and the list of allowed players follow in v0.10.

Until v0.7 every player can see every API stat, and the developer guide says so, so no mod publishes private values before. From v0.7 a definition may suggest a mode, for example Private for a bank balance; a mode the server sets for the stat or its category wins.

A mode applies to one stat ID. An API stat whose value function reads other stats on its own is not covered by their modes, so a mod can show a Private stat through a stat of its own; the admin guide says so and suggests setting a mode for such stats too. A mod on the server can send any data anyway, so this is a note for admins, not a rule Scoreline can enforce. From v0.13 combined stats take the strictest mode of their inputs, value functions that declare what they read included (see Combined stats).

**Who sees a player's stats (v0.7, allowed players from v0.10)**

Two rules apply, and a value is sent only if both allow it: the server's mode for the stat, and the player's own choice. A player can therefore make things stricter than the server, never more open. Players always see their own values, unless the stat is Off.

| Player's choice | Who sees the stats |
| --- | --- |
| Server default | Everyone, but nobody for Opt-in stats |
| Everyone | Everyone, Opt-in stats included |
| Teammates | Players in the same team |
| Nobody | Nobody else |

- **Allowed players (from v0.10)** are added to the choice: "Teammates" with two listed players means the team and those two. With "Everyone" the list changes nothing. It does not override the server's mode: a stat in the Teammates mode stays inside the team, and a Private stat stays private.
- One choice and one list apply to all stats. A choice per stat would be hard to keep track of for little gain.
- **Team** means Minecraft's own teams (`/team`). A player without a team has no teammates. Teams of other mods count only if those mods also set the Minecraft team.
- Some servers use teams for ranks or name colours, which makes everyone with the same rank a teammate. The setting's tooltip and the admin guide say so.
- **The list (from v0.10)** works in one direction: listing a player does not show their stats in return. Entries are stored by UUID, so a renamed player stays listed. Only players who have joined the server before can be added. The server does not tell a player that they were listed.
- The server checks the team and the list for every request, so a change applies from the next one, also to history recorded earlier. What a client has already loaded stays in its memory until it disconnects.
- In the TAB list, a value the requester may not see shows "–", like a missing value.
- The choice and the list can be changed in the settings screen and by command. The command also works for players without the mod, whose stats others see too.
- From v0.11, the shared snapshot stays the same for all requesters and also holds each player's team, choice and list. The check runs on that copy when an answer is built, off the main thread, so a change can then take up to one refresh interval to apply.

| Considered | Decision | Reason |
| --- | --- | --- |
| Teammates only as a player's choice | Rejected | An admin could not keep a stat inside teams, for example on a team PvP server |
| "Selected players" as a fourth choice instead of a list that adds to the choice | Rejected | Teammates plus a friend outside the team would not be possible |
| The list of allowed players already in v0.7 | Moved to v0.10 | It needs its own screen, commands, storage and payloads, and would delay the graph; the choice works without it |
| A list of blocked players | Left out | Not needed so far; can be added later without changing the choice |

**Admin controls**

- Set any stat or category to Off, or switch history off entirely.
- Set the finest detail others may see.
- Decide who may open graphs: everyone, operators only, or nobody.
- Delete any player's history.

**Player controls**

- Choose who sees their stats, and from v0.10 list allowed players (see above). For everyone else the player's data disappears from graphs and columns; their own view keeps working.
- Delete my history.

**Other rules**

- A one-time chat notice on join says that statistics are shown to other players (from v0.8 also: recorded over time) and names the command for the controls.
- All privacy rules are enforced on the server before data is sent.
- Data stays on the server. Clients keep tiles in memory for the session only.
- Minute and hour data can stay on disk up to one tile span longer than its retention (one day for minutes, one month for hours), and the log holds up to one hour of snapshots.

**Deletion and backups (v0.10)**

A deletion must not be undone silently when an admin restores a backup made before it. A player who deleted their history and left cannot notice that it came back.

| Idea | Source | How Scoreline uses it |
| --- | --- | --- |
| Data in backups that cannot be edited is "put beyond use", and the deletion is applied again when a backup is restored; a minimal suppression list of erased IDs may be kept for that purpose | UK ICO guidance on the right to erasure | A deletion list, applied again at every server start |
| A deletion is recorded as a marker; if the marker disappears before an older copy of the data, the data comes back | Tombstones in Cassandra ("zombie" data) | Entries in the deletion list never expire |
| Encrypt each person's data with their own key and delete the key to make every copy unreadable | Boneh and Lipton, "A Revocable Backup System" (1996); Perlman, "The Ephemerizer" (2005) | Rejected: the key store has the same backup problem, losing it destroys all history, and every tile would need encryption |

- Every deletion, by the player or by an admin, adds an entry to the deletion list: the player's UUID and the deletion time in UTC. The file starts with a format version and is written to a temporary file and renamed.
- The list lies outside the world folder (path in the server config). Its entries never expire.
- At each server start, a player folder whose baseline time is earlier than that player's deletion time is deleted again. Replaying the log skips that player's entries from before the deletion time. A player who came back after the deletion has a later baseline and keeps their new data.
- The server log reports how many deletions were applied again.
- `/scoreline privacy deletions` lists the entries, so an admin can check after a restore that the list itself was not rolled back.
- Limit: if the deletion list is restored from the same old backup, the deletion is lost. The admin guide says to keep the list out of restores or to keep a copy elsewhere.
- The delete confirmation says: this deletes Scoreline's history, not Minecraft's own statistics (the TAB columns keep showing those); backups may still hold the data until they expire; the server deletes it again when such a backup is restored.

Admins of public servers with EU players may have data-protection duties. The delete command, the deletion list and the join notice give them tools for that; this is not legal advice.

## Data correctness (v0.8)

Each situation that could make the history wrong or misleading has a fixed rule.

Every stat declares its kind. This follows [Prometheus](https://prometheus.io/docs/prometheus/latest/querying/functions/), the most widely used monitoring system, which is strict that a value which can decrease must not be a counter.

Scoreline does not take over Prometheus's reset rule, in which the value after a decrease counts as new increase. That rule assumes a counter starts again from 0. In Minecraft a counter usually drops to an earlier value: a crash loses the minutes since the last autosave, or a backup is restored. The rule would then credit the player's whole remaining total as gain. So a decrease starts a new baseline for that stat: the value is recorded and no gain is counted. This matches the "unknown start" case of the [OpenTelemetry metrics data model](https://opentelemetry.io/docs/specs/otel/metrics/data-model/). Nothing is lost by this, because every value is seen at join, before the player can play.

Two ways to draw the line after a decrease were considered. Showing the true total, which drops, is the standard behaviour because it matches the TAB column and the vanilla statistics screen. Showing accumulated activity, which never drops, could be offered later as a display option, since raw values and markers are both stored.

| Situation | Rule |
| --- | --- |
| A counter's value goes down (stat reset, restored backup, crash) | New baseline for that stat: the raw value is stored with a marker and no gain is counted. The graph line shows the true total and drops, with a marker. Gains are never negative |
| Server crash | Minecraft saves stats only at autosave, logout and server stop, so after a crash the stats are older than the history. The minutes already recorded are kept, and the drop at the next join follows the rule above. Play that is repeated after the crash counts again; this is at most one autosave interval |
| A player's stats file is missing or unreadable | Minecraft loads it as empty, so every counter goes down and follows the rule above |
| A stat that legitimately goes up and down | It must be declared a gauge. No decrease detection; tiles store minimum, maximum and last value |
| First join of a player with the mod installed | Player baseline ("history starts here"): counters above 0 are stored with "unknown start" and no gain; all other counters are 0 from here on, so their first entry is a real gain |
| A stat enters the recorded set later (mode Off to on, new API stat, new mod, renamed ID) | Above 0: stored with "unknown start", no gain. At 0: nothing is written |
| A stat leaves the recorded set (mode to Off, API stat switched off, mod removed) | A "recording stopped" marker is written. The graph shows a gap, not a flat line |
| A value rose while nothing was recording (the server ran without the mod, an edited stats file) | Found at join by comparing with the state file. The new value is stored with a "changed while not recorded" marker and is not counted as gain |
| History deleted while the player is online | A new baseline is taken at once |
| A backup from before a deletion is restored | The deletion is applied again at server start from the deletion list (see Deletion and backups under Privacy) |
| Server clock jumps backwards | No snapshot is written until the clock has passed the last one; a warning is logged |
| Time zones, daylight saving time | Timestamps are stored in UTC and shown in the player's local time |
| Server downtime | No snapshots; the line stays flat |
| Player renames | History is keyed by UUID; names are looked up for display. On offline-mode servers a rename creates a new player (documented) |
| Crash while writing the log | Each entry has a length and checksum; a broken last entry is skipped at startup |
| Crash while packing a tile | Tiles are written to a temporary file and renamed. The open tile is deleted only after the rename, so packing is simply done again |
| Crash while writing a state file or a baseline | Written to a temporary file and renamed, before any entry that depends on it. After a crash the older state file is brought up to date from the log |
| File format changes | Every file starts with a format version |
| A mod with stats is removed | Its stats leave the recorded set (see above). The data stays in the files and is not offered while unregistered |
| A stat ID is renamed by an update | Old and new ID appear as separate stats; no automatic merging. The new ID enters the recorded set with "unknown start" |

## Testing

Everything that decides something is tested by machine; only the thin layer that draws on screen is checked by hand.

**Splitting drawing from deciding**

- All layout and interaction decisions are computed in plain code that returns what to draw and where: column widths, shortened names, which lines are highlighted, which tiles to request, what the hover box lists.
- That code is unit tested. The layer that actually draws only executes those results; a person checks it on the screenshots the client startup check attaches to the pull request (see Testing).
- Two alternatives were rejected: testing logic only (layout bugs are found late), and comparing screenshots automatically against stored ones (fails for unrelated reasons such as a new font or graphics driver, and tool support differs between loaders). The screenshots are for a person to look at, not compared.

**Kinds of tests**

| Kind | What it covers | How |
| --- | --- | --- |
| Unit tests | Encoding, levels, retention, baseline and decrease rules, recorded-set changes, request budget, formats, config validation, layout decisions, the server's and client's protocol handling; from v0.8 the overload rules of the history hand-over queue, step by step | JUnit in `common`, with fakes for the loader's services; Minecraft classes allowed, no running game; time is passed in, so tests run on a fake clock |
| Property tests (from v0.8) | Rules that must always hold, for example "a tile's start value plus its differences equals the next tile's start value" and "all levels show the same total at a shared boundary". Until then, the fuzzers' round trip ("what decodes, re-encodes to the same payload") is the property test of the codecs | Thousands of random inputs per rule |
| Payload sizes | The largest legal message of every payload stays below Minecraft's limit in its direction, the whole hello included (v0.6) | Built with every field at its limit and encoded in a unit test |
| Protocol compatibility | Today's code reads the messages of every earlier protocol version, and (from v1.0) earlier releases read today's messages | Stored example messages per protocol version (golden files), read by one generic test; see Mixed mod versions and Gates |
| Simulation, correctness run (v0.8) | The history engine over more than a year: every tile of every level is created, closed, packed and deleted, across a year boundary and every retention limit; scripted events (crash, restored backup, a mode set to Off, a clock jump, overload); exact sizes (bytes per stored change, files per player) | Plain Java on a fake clock with a few players; every result is compared with a simple in-memory record of the true values |
| Crash safety (v0.8) | Startup recovers everything before a broken log entry, and every failed write leaves the files recoverable | The log is cut off at a position, or a test file layer behind `HistoryStore` fails the *n*-th write; record boundaries and a sample on pull requests, every position before a release |
| Microbenchmarks | Time and allocated bytes per operation of the logic code (decode, request rules, building and encoding a response; later snapshot, tiles and storage), compared with the old version | JMH with its allocation profiler (`-prof gc`) in `common`; one benchmark per operation, not per method. A method an operation reaches gets its own benchmark only when the operation's scenarios cannot reach one of its own (typical, worst, cheap, scaling), when the operation calls it many times (per player, per cell), or when several hot paths share it |
| Mutation testing | Whether the tests check results, not only run lines: small changes to the code (`<` to `<=`, a removed call) must make a test fail | PIT on `common` and on the development tools (`tools`), run in full: it takes under a minute |
| Fuzzing | Decoding of what clients send to the server: malformed input must be rejected, never throw unexpected exceptions or allocate without bound. Scoreline is public, so a server may have players with modified clients | Jazzer (`@FuzzTest`); found inputs are kept and run in every build |
| Game tests, server side | The mod loads, hello is sent, a request gets the right answer, hidden stats are not sent, the request budget holds; a vanilla client gets no Scoreline message and still plays, and appears in modded clients' lists; a hostile modified client (flooding, the largest request, unknown or hidden stats) cannot harm the server; a player who leaves is forgotten, also over many joins and leaves; from v0.11, the work per tick does not grow with the number of players holding TAB (counted, not timed) | Minecraft's game-test framework on a headless server with mock players; a mock player's connection can act as a modded or a vanilla client |
| Jar check | The published jar is complete: version filled in, service registrations present, no test classes, no spark | Opens the built jar in the build, without starting Minecraft |
| Smoke test | A dedicated server starts with the **built jar**, logs Scoreline's version and stops cleanly; from v0.6, Scoreline finds the stats of the example mod's jar there, and the example mod alone also starts without Scoreline | A dedicated server with the jars in its mods folder, stopped with `stop`; from v0.6 twice, with both mods and with the example mod only |
| Load run | 50 mock players, each asking at the default refresh interval for 30 seconds, get every answer: the request budget never refuses a client that follows the protocol, and nothing is dropped under sustained load. Correctness only: its timings are uploaded for reading, never compared | The manual profiling run's load on a headless server, nightly and before a release |
| Client startup check (from v0.3) | The built jar loads in a real client with the right version, and all client hooks attach. It also takes screenshots of the drawing layer (the TAB view with a few players, the TAB view with more players than fit, "+N more" (from v0.5 the scroll bar) and a scrolling header, the settings screen, from v0.5 the stat picker, later the graph screen) and attaches them to the pull request | A real client on a virtual display, started once and quit; see New Minecraft versions |
| Client against servers (from v0.3) | The modded client joins a vanilla server and sends no request, and joins a modded server and gets a response | The client startup check, extended to join a local vanilla server, then a local modded server |
| Manual runs | Speed under load: the load run started by hand, with Java Flight Recorder's method timing read by a person. Storage volume (from v0.8): 50 always-online players for a year on real files, reporting bytes, file counts and the time of writing, packing and deleting | Started by hand when a change makes them worth it; never a gate |
| Real server | Behaviour with real players over days | The alpha and beta builds on the modpack server, with the debug command for timings |

A load test that times the whole mod every night was considered and left out; the load run above checks only that every request is answered. Load testing looks for problems that only appear under load ([Jiang and Hassan](https://www.eecs.yorku.ca/~zmjiang/publications/tse2015_jiang.pdf)): wrong results, leaks, broken overload handling, and slowness. The first three are exact and are covered by the unit, game and simulation tests and the load run above. Tick time on shared build machines varies too much to show Scoreline's small share ([Meterstick](https://www.arxiv.org/abs/2112.06963)), so speed under load is checked by hand.

The individual test cases, including boundaries, invalid input and failure cases, are designed per task when each version's implementation plan is written.

**Gates**

- Every test must pass before a change is merged.
- Coverage gate on the logic code: at least 95% of lines and 90% of branches. Logic code is everything that decides something: encoding, levels, protocol, settings, layout decisions and the API.
- The drawing layer and the loader glue are excluded from the gate, because by design they hold no logic. Shared code that talks to the game is not excluded: it gets the game's objects passed in, so unit tests reach it.
- The development tools (`tools`, for example the performance comparison) have a stricter gate: 100% of lines and branches. They are small, and they decide whether a pull request fails. Only a launcher whose sole job is to exit the process with the result is excluded.
- Every method of the logic code that the hot paths reach is also reached by a benchmark. The hot paths start at a short list of loader listeners that run per tick or per network message; everything they call is hot, and code that runs only at startup or on a command is not. A static check of the compiled classes enforces this in every build; code that only prepares a benchmark's input does not count. Benchmarks measure operations, so one benchmark covers every helper its operation calls.
- Performance is compared, not measured against fixed numbers. Shared build machines are too noisy for numbers stored over months: one study measured 26% to 81% false alarms for naive regression checks in the cloud ([Laaber et al.](https://research.chalmers.se/en/publication/?id=511491)). Medians are stable, and two versions run side by side on the same machine compare well. So each round of a comparison runs the old and the new version one after the other on the same machine, and the comparison takes the median over all rounds for time, where single runs can be far off, and the average for allocated bytes, where each JVM settles on one of a few levels and a median would jump between them. Both versions get one sample from every machine, so a faster or slower machine moves both alike. The nightly and the release comparison run their rounds as parallel jobs, one machine per round, and a last job compares them: the time a comparison takes then grows with the benchmarks of one round, not of all rounds, and new benchmarks need no change to the workflows. A round job that uses three quarters of its time limit leaves a warning on the run, so the limit is raised before a round runs into it. The benchmarks stay runnable against any earlier tag, which is the baseline for later work.
- Both versions are measured with the same ruler: the new code's benchmark sources and the new code's measurement settings, built against each version's own logic code. A change to a benchmark's input or settings then changes both sides alike, and only the code difference is measured. If the new benchmarks do not compile against the old code (an interface changed), each version uses its own benchmarks and the comparison says so.
- The performance job fails only on a clear regression. The limits are set in the plan: generous for time, tighter for allocated bytes, which vary much less.
- The performance comparison is split by how much each signal costs to measure well:
  - **Allocated bytes on every pull request**, blocking. They are nearly exact, so one short round is enough, and a pull request waits only a few minutes. A regression is measured once more before it fails the pull request, because a single JVM can differ by one compiler decision.
  - **Time nightly on `master`**, only if `master` changed since the last nightly run; the baseline is the commit that run checked. Nobody waits for it, so it runs enough forks and rounds for stable medians. A regression opens an issue naming the commits in between.
  - **Everything before a release**, compared with the previous release, blocking. A feature may make existing work slower on purpose: such a regression is accepted by listing the metric and the reason in a file, in the pull request that causes it, so it is a decision, not an accident. Every comparison reads the list (pull request, nightly, release), the changelog notes it, and the release starts the next list empty.
- Storage sizes are exact: the simulation's correctness run checks them on every pull request that touches history code, so a format change that makes the files larger is a decision too.
- The slower checks run where their code changed: mutation testing on pull requests that change logic code or its tests, fuzzing on pull requests that change payload code, and from v0.8 the simulation on pull requests that change history code. The release workflow runs all of them, with every crash position and fuzzing for its full time. The saved fuzzing inputs run in every build. Each check also has a manual button.
- The smoke test, the load run and, from v0.3, the client startup check run nightly, before a release and on the pull request the version check opens for a new Minecraft version. The client startup check also runs on pull requests that change the drawing code, so their screenshots are there to look at. The jar check runs in every build.
- Before a release that changed a stored example message, the golden test of one earlier release per protocol version of the current major version reads today's messages (from v1.0; see Mixed mod versions). That release's own test is used, so the check runs the code players actually have.
- The released example messages never change: the build fails if a protocol version folder differs from a release that contains it. Only releases the branch contains count, so a branch for an older Minecraft version does not fail over messages it does not have yet.
- Every loader gets the same game tests and the same client startup check (from v0.12), so any loader can be the first one released for a new Minecraft version. The test cases are shared code; each loader adds only how the tests start and how a mock player connects. Quilt runs the Fabric jar, so it gets the smoke test with the built jar. The API's game tests and the smoke test need Example Mod, so it gets a Fabric build too.

**New Minecraft versions: what the tests can and cannot tell**

| What changed in Minecraft | Caught by | Signal |
| --- | --- | --- |
| Renamed or changed game code that Scoreline calls | The build on the new version | The version-check pull request fails with the compile error |
| Code that a hook (mixin) attaches to | Smoke test and client startup check, both with the built jar | The game stops at startup, because all hooks are configured to fail hard instead of being skipped |
| Behaviour on the server | Game tests, including tests that pin down the vanilla behaviour Scoreline relies on, for example "a mock player's death raises the deaths stat by one and the change hook sees it" | A failing game test |
| The look or layout of the TAB list or screens | Nothing automatic | The screenshots of the client startup check, which a person looks at before merging |

- The unit tests in `common` do not run the game and say little about compatibility: they only show that the Minecraft classes they use still compile and behave the same outside a running game.
- The client startup check starts a real client once with the built jar, just far enough to confirm that Scoreline loaded with the right version and all client hooks attach, and takes the screenshots. It then joins a local vanilla server (offline mode) and a local modded server in turn, and quits. It passes when the client's log shows no request on the vanilla server and a response on the modded one. Nothing else is compared automatically: on a new Minecraft version, and when the drawing code changed, a person looks at the screenshots in the pull request before merging. It needs the vanilla server jar from Mojang, whose EULA the workflow accepts. How it runs on a build machine (a virtual display, or a lighter launch if NeoForge offers one) is decided in v0.3.
- Each mod file declares the Minecraft line it supports, for example 26.3.x. Patch versions need nothing; a new line such as 26.4 always needs a new release.
- Green pull request: look at the screenshots and merge, no code changes. Red pull request: the log shows what broke.

## GitHub setup: tests, releases, version checks

Five GitHub Actions workflows cover the routine work: every change is built and tested, every pull request and every changed night on `master` get the thorough checks, a release is started by hand with a version bump and finished when its pull request is merged, and a daily job reports new Minecraft versions. The release flow follows the one used in the apihistory project.

**Workflows**

| Workflow | Runs when | What it does |
| --- | --- | --- |
| Build and test | Every push and pull request | Builds all loader modules, runs unit tests, the saved fuzzing inputs and game tests, checks coverage and the jar's contents, uploads the jars |
| Thorough checks | Every pull request; nightly on `master` if it changed since the last nightly run; plus a manual button with an optional baseline (a tag or commit) | On a pull request: compares the allocated bytes of the microbenchmarks with the pull request's base, and runs mutation testing, fuzzing, (from v0.3) the client startup check (screenshots, then a vanilla and a modded server) and (from v0.8) the simulation where their code changed. Nightly: compares time and allocation of the microbenchmarks for the last checked commit and `master` on the same machine, runs the smoke test with the built jar, the load run and (from v0.3) the client startup check, and opens an issue on a failure. Writes the comparison into the job summary and uploads the JMH results and reports |
| Release | Started by hand, with two dropdowns: patch, minor or major; release, alpha or beta (from v0.8) | Runs the release checks, then opens the release pull request with auto-merge and ends |
| Publish | A release pull request from the GitHub App is merged (closed as merged), into `master` or an `mc/` branch | Tags the release's commit, builds once, drafts the GitHub Release; store uploads and publishing the draft wait for approval |
| Version check | Daily, plus a manual button | Compares the newest Minecraft release with the supported one and checks whether NeoForge, Fabric, Quilt and spark have builds for it. The manual run takes a Minecraft version and a mod version and prepares that port, also for an older Minecraft version (see Minecraft versions and loaders) |

By step: build and test and the release flow up to GitHub Releases exist from v0.1; game tests and the thorough checks from v0.2; the client startup check and the CurseForge upload from v0.3; the Modrinth upload and the version check from v0.12.

**Automated tests**

The kinds of tests are described under Testing.

The build-and-test workflow runs them on every change, so a failing test blocks the merge.

**Release details**

1. **Version:** next version = last release's tag (`vX.Y.Z`) plus the chosen bump; for an alpha or a beta also its number (see Pre-releases). Without any tag the release stops with an error, because since v0.1.0 that can only mean a checkout without tags. From v0.12 the last release is the newest one the branch contains, and a number already used for any Minecraft version is skipped (see Minecraft versions and loaders).
2. **Prepare:** with the GitHub App token, create `release/vX.Y.Z`, update the version in `gradle.properties`, run git-cliff so the unreleased changelog section becomes this version's, commit `chore(release): vX.Y.Z`, open the pull request and enable auto-merge. The Release workflow ends here: nothing waits for the merge, so the pull request's checks may take as long as they need, and no token has to outlive them.
3. **Tag:** the merge of that pull request starts the Publish workflow. It runs only for a merged pull request from a `release/v*` branch that the GitHub App opened, takes the version from the branch name, tags the merge commit `vX.Y.Z` and verifies that it equals the version in `gradle.properties` on that commit. When an existing mod version comes to another Minecraft version or loader, the release branch's last commit is tagged instead (see Minecraft versions and loaders).
4. **Build:** build the jars once, after the full test suite has passed.
5. **Draft:** create a draft GitHub Release with this version's `CHANGELOG.md` section as its body and the jars attached.
6. **Publish:** the upload to CurseForge (from v0.3) and to Modrinth (from v0.12) waits for the maintainer's approval. The project page comes from `store/` (name, summary, description and gallery): a feature's pull request updates it, and once the release is published, the maintainer copies the changes to CurseForge by hand, because its upload API only takes files. Modrinth's API can change all of it, so `store/` is laid out to be uploaded from v0.12. From v0.6 the API jar goes to Maven Central, after the same approval: a published version can never be changed or deleted there.
7. **Announce (from v0.3):** publishing the draft updates `update.json` on the docs site (see Update check), so the update runs on the release's published event. Until v0.4 the maintainer publishes it by hand; from v0.5 the Publish workflow publishes it after the maintainer's approval, in an environment of its own next to the uploads'. The review dialog lists the waiting environments with a checkbox each, so the draft and the uploads are approved together or one at a time.

- A release pull request whose checks fail stays open: fixed on its branch, it merges by itself and the release goes on. Closed without merging, it ends the release; deleting its branch lets the same version start again. While a `release/v*` branch exists, the Release workflow refuses to start, so only one release is open at a time. Branches that bring an existing mod version to another Minecraft version or loader do not count (from v0.12): a port that waits for a fix must not hold up a release. If the Publish workflow fails after the merge, re-running it finishes the release.
- The version lives in `gradle.properties`; the build writes it into the mod metadata of each loader. Only the Publish workflow builds with `-Prelease` and gets exactly that version. Every other build is a development build and says so in the mod list, the log and the jar's name: `0.5.1-dev.g56f4445` after 0.5.0, with the patch raised so that it sorts after the last release, the commit's short hash, and `.dirty` for uncommitted changes.
- A dry-run option shows the next version and changelog without creating anything.
- v0.1 to v0.4 are published as alpha, v0.5 to v0.14 as beta, and 1.0 onwards as release; a pre-release named alpha is always published as alpha, one named beta as beta. CurseForge leaves a project whose files are all alpha out of its search, which suits the builds meant only for the modpack test; from v0.5, when the columns can be chosen, the mod is worth finding.
- The changelog is generated from commit messages, so commits follow the conventional format (`feat:`, `fix:`, `chore:`).
- Store uploads use an existing action for mod uploads (for example `mc-publish`); its support for 26.x must be checked first. API tokens are stored as repository secrets.
- Jar names follow `scoreline-<mod version>+<Minecraft version>-<loader>.jar`. From v0.12 the tags carry the Minecraft version too, such as `v0.12.0+26.4` (see Minecraft versions and loaders); the steps above write `vX.Y.Z` for short.
- GitHub's immutable releases are on until v0.11 and are switched off before the first v0.12 release, because a late loader's jar is added to a published release (see Minecraft versions and loaders). In their place, the workflows only ever add a file to a published release: they never replace or delete one, and never move a tag.
- **The API jar (v0.6)** is published to Maven Central, signed and with its sources and Javadoc, as Central requires. Decided in v0.6: most Gradle builds already use Central, so a mod author adds one line. GitHub Packages needs a personal token even for public packages; a repository on the docs site would make other mods' builds depend on the docs branch.
- The `master` branch, and from v0.12 every `mc/` branch, is protected: changes arrive by pull request, and the build workflow must pass.

**Pre-releases (from v0.8)**

The Release workflow can publish any later version as an alpha or a beta first, so a new feature can be tried before everyone gets it. It is built in part 2 of v0.8, whose recording is the first one.

- **Choosing:** next to the bump, a second dropdown offers release (the default), alpha and beta. The bump names the version the pre-release leads to, always counted from the last release: after v0.7.0, "minor" with "alpha" gives `0.8.0-alpha.1`, the same again `0.8.0-alpha.2`, "minor" with "beta" `0.8.0-beta.1`, and "minor" with "release" `0.8.0`.
- **Order:** alpha, then beta, then the release, as in [semantic versioning](https://semver.org/#spec-item-11). An alpha after a beta of the same version is refused, because it would count as older. Every script that looks for the previous version uses this order; git's own version sort puts `v0.8.0-alpha.1` after `v0.8.0` unless told otherwise.
- **Same checks and same way** as a release: the release checks, the pull request, the tag, the draft and the approvals.
- **Channel:** the stores get alpha or beta as the file's type, and GitHub marks the release as a pre-release. Until v1.0 ordinary releases are published as beta too, so a store's filter does not separate a beta from them; until then an unfinished feature is published as an alpha.
- **Not announced:** a pre-release changes neither `update.json` nor the docs' `latest`, so nobody who did not choose it is told to install it. The `dev` docs describe it.
- **Changelog:** a pre-release's notes list the changes since the tag before it, pre-releases included. `CHANGELOG.md` keeps them under "Unreleased", and the release's section lists everything since the last release.
- **API jar:** a pre-release publishes none to Maven Central, where a version can never be deleted.
- **Development builds** after a pre-release add to its version instead of raising the patch: `0.8.0-alpha.1.dev.g56f4445` after `0.8.0-alpha.1`. That sorts after alpha.1 and before alpha.2, while a raised patch, `0.8.1-dev`, would count as newer than 0.8.0. The build accepts such a version in `gradle.properties` from then on.
- **Docs links:** in a pre-release, and in a development build after one, the settings screen's links open the `dev` docs, the only ones that describe it.

**Update check (from v0.3)**

NeoForge checks for mod updates at game start: it reads the JSON file named by `updateJSONURL` in `neoforge.mods.toml` and marks the mod in the mods list when a newer version exists.

- One `update.json` covers every supported Minecraft version. Its `promos` hold `<Minecraft version>-latest` (and from 1.0 `<Minecraft version>-recommended`), and one section per Minecraft version holds the changelog line of each release. A game reads only the entries for its own Minecraft version, so a release for an older Minecraft version updates only that version's entries. A version is written into it only once its release holds a NeoForge jar, because only NeoForge reads it.
- The file lives at the root of the docs site, outside the versioned docs, because it holds the state of all Minecraft versions while `master` knows only the newest one. Each release reads the current file, updates its own Minecraft version's entries and writes it back. The docs workflow writes it and never runs twice at once, so two releases cannot overwrite each other.
- It is updated only after the release is published (Release details, step 7), so it never announces a version players cannot download. The GitHub Release is available at once, also while a store upload is still in CurseForge's review.
- Its `homepage`, which the "Open update site" button of NeoForge's update screen opens, is the changelog page of the docs (see Documentation), not a store page, so players land on the docs and see what is new. Decided in v0.5; before, it was the download page.
- Fabric has no built-in update check. From v0.12, Mod Menu finds updates of mods hosted on Modrinth by itself.

**Minecraft versions and loaders (from v0.12)**

Decided in December 2026. The mod version says what Scoreline can do. The same mod version can exist for several Minecraft versions and loaders, and these need not appear on the same day.

*Which versions get what*

- Only the newest Minecraft version gets every new feature by itself. Any other is brought to a newer mod version by a run started by hand, so an old version costs work only when the maintainer chooses it. There is no promise how long a Minecraft version is updated; the download page shows the newest mod version for each.
- A feature that an older Minecraft version or its loader cannot support is left out there, and the download page says so.
- Minecraft versions before 26.1 come after v1.0 at the earliest, chosen by how many players use them (for example 1.21.1 and 1.20.1). They need an older Java (21 and 17) and other network and drawing code.
- Quilt: the Fabric jar is also offered for Quilt, for the Minecraft versions Quilt supports and after the built jar has started on Quilt. Quilt ended its own API mods with 26.1, and Scoreline would use none of them.
- A release on a NeoForge beta is fine once every check passes. NeoForge's first build without the beta mark came 54 days after its first beta for 26.2, and 26 days for 26.3.
- One jar covers the small updates of a Minecraft version (26.4 and 26.4.1), but not two versions such as 26.3 and 26.4, whose screens differ.

*Branches and tags*

| What | Name | Rule |
| --- | --- | --- |
| Newest Minecraft version | `master` | All new features |
| Older Minecraft version | `mc/26.3` | Created with its first update by hand; deleted when it is no longer updated, since its tags keep the history |
| Release branch | `release/v0.12.0+26.4` | Short-lived; merged into `master` or an `mc/` branch |
| Tag and GitHub Release | `v0.12.0+26.4` | One per mod version and Minecraft version, with the jars of every loader; a late loader's jar is added to it |
| Late loader | `v0.12.0+26.4-neoforge` | Only a tag, which marks the commit the jar was built from. The jar goes into the GitHub Release `v0.12.0+26.4`, so players find every loader in one place |

- Tags up to v0.11 keep the form `vX.Y.Z`. The scripts read both forms and look only at tags the branch contains; otherwise a release for an older Minecraft version would pass for the previous one.
- **Numbers:** a number stands for one set of changes and is never used twice. A fix that only one loader or Minecraft version needs takes the next free patch number and is published only there: 0.13.1 for 26.3 may appear after 0.15.0 for 26.4, because semantic versioning orders versions by number, not by date. The others skip that number.
- **Only the newest Minecraft version's release** is marked "latest" on GitHub and updates the docs.
- **The API jar** is published once per mod version and Minecraft version, as `0.12.0+26.4`. A late loader publishes none, and an older Minecraft version can get its own later.

*Bringing an existing mod version to another Minecraft version or loader*

1. The daily version check finds a new Minecraft release and opens an issue listing which loaders and which spark build are ready. It starts as soon as one loader is ready; switches in `gradle.properties` turn each loader on or off for the build and the release. For an older Minecraft version, the maintainer starts the same workflow by hand with the Minecraft version and the mod version.
2. The workflow creates the release branch:
   - **New Minecraft version, or a late loader:** from the tag of the newest release, not from `master`, so no unfinished feature gets into the jar. The pull request goes to `master`.
   - **Older Minecraft version:** from its `mc/` branch, into which it merges the tag of the chosen mod version. If there is no such branch yet, it is created from the newest release for that Minecraft version, or from the chosen mod version's tag if there never was one. The pull request goes to the `mc/` branch.
3. It sets the version numbers (Minecraft, the loaders, spark, whose file ID is cleared if it has no build yet) and runs every check. A merge conflict or a failed build is linked in the issue or on the pull request with its log, and is fixed on that branch. These pull requests do not merge by themselves, because a person looks at the screenshots first.
4. A late loader's branch may change only that loader's module and its version numbers, and the workflow checks this. If shared code needs a fix, it becomes a new patch version for every loader.
5. After the merge, the last commit of the release branch is tagged, built and published, not the merge commit, which may hold newer features from `master`. For the same reason `master` is never merged into such a branch; the workflow checks this too. A late loader's jar is added to the existing GitHub Release after the maintainer's approval, with a line in its notes, and uploaded to the stores as a further file of the same version. Adding a file does not publish the release again, so for a NeoForge jar the workflow starts the update of `update.json` itself. If the pull request conflicts with `master`, the conflict is resolved on a second branch that merges both.

Until the version check exists, the spark file ID is updated by hand with a Minecraft update.

- Bot pull requests (release, version check) are opened by the GitHub App.
- Workflow actions are referenced by major-version tag and updated by hand; no Dependabot.

*Considered and left out*

- One branch for all 26.x versions, with the differences marked in the code: every change would have to build for every version, which does not fit updating older ones by hand, and versions before 26.1 would need their own branches anyway. A test build of the v0.6 code in December 2026 failed to compile in 2 files on 26.2, 4 on 26.1.2 and 3 on 26.4.1, so merging a release into a 26.x branch is small work.
- A branch per Minecraft version without `master`: many branches, and the release, docs and protection rules are built around `master`.
- A new mod version for every loader when a late one arrives: players would be offered an update without changes.
- A GitHub Release of its own for a late loader, which would allow immutable releases to stay on: players would have to look for their loader in several releases.

## Documentation

The documentation is an MkDocs site with the Material theme on GitHub Pages, with one docs version per minor release whose docs changed, plus `dev` (managed by `mike`), following the apihistory setup in a lighter form.

A minor release that changes no page joins the newest docs version, as NeoForge's docs do: that version takes the new minor's name, the minors it covered become aliases of it (their addresses keep working), and the version selector shows the range, for example `0.4 – 0.6`. Pages that are shared between versions (see Rules) do not count as a change.

The site lives at GitHub's default address, `https://4source.github.io/scoreline-minecraft-mod/`, with no own domain. Every released jar keeps this address for good (`updateJSONURL`, and the `homepage` in `update.json`), so the GitHub account and the repository are not renamed. If an own domain is added later, the old address must keep serving `update.json`, for example through a redirect page.

Until v1.0, only the latest docs are published. Kept versions, one per minor release whose docs changed, start with v1.0. Decided in v0.5, moved from the public launch to the stable release.

**Structure, by reader**

The pages everyone needs come first, without a section; then what Scoreline shows; then one section per reader.

| Section | Content |
| --- | --- |
| (none) | Home; download, with the supported Minecraft, Java and loader versions; installing, on the client, the server or both; the config files, with the rules both files follow, the modpack defaults among them; common issues, each with its cause and fix, for the version the docs describe |
| Features | The TAB list, choosing TAB columns, stats from mods, later the graph screen |
| Players | The client configuration: the settings screen and every client setting; choosing who sees your stats |
| Server admins | The server configuration: every server setting; stat modes with examples; commands; later storage sizing and retention |
| Mod developers | Getting started (add the dependency, write a provider, register it, see it in the TAB list); when a mod needs the API and when Minecraft's statistics; defining stats, each part of a definition with its code (what a stat is about, ID and name, counter and gauge, no value, formats, icon, limits), with a link to Example Mod's source; concepts (who sees a stat, errors, what may change until v1.0); API reference |
| Release information | Changelog |

A page's address does not follow its section: the pages without a section and the changelog lie at the site's root (`download/`, `install/`, `config-files/`, `common-issues/`, `changelog/`), the others below a folder for their topic (`features/`, `players/`, `admins/`, `developers/`). So a section can be renamed or regrouped without moving a page that other docs versions or outside links reach.

**Rules**

- The API reference is part of the docs site, an overview and a page per class in a menu group that folds, written from the `api` module's Javadoc when the site is built, so each docs version has its own. Not Javadoc's own HTML: it looks different and has neither the site's navigation nor its search. The generator, a doclet, is part of the `tools` module.
- The configuration reference is two hand-written pages, one per settings file: the client configuration under Players, the server configuration under Server admins, each linking to the other. Each has one generated block per setting of its file. The block holds the facts from the setting definitions in code, which also feed the settings screen: the name in the screen, the key, the default, the allowed values and the version it arrived in. What the setting does and the effect of changing it are written around the block, at whatever length they need; the in-game description is only the short version. The heading above each block carries the setting's key as its id (`{ #key }`), so the settings screen links to the heading (from v0.5) and the link survives a renamed setting. The build fails if a block is out of date, a setting of the page's file has no block, a block names a setting that no longer exists, or the heading above a block lacks the setting's id. The generator is a development tool in the `tools` module and never part of the mod.
- Publishing a release deploys the docs for that version.
- The **download page** links to every place the mod can be downloaded from: CurseForge (from v0.3), Modrinth (from v0.12) and GitHub Releases. It lists the supported Minecraft versions and loaders with the newest Scoreline version for each, and from v0.12 the features an older Minecraft version lacks. It has a fixed address that always shows the current page, `download/` at the root of each docs version, because older docs versions load it by its path. It never moves; neither does the changelog's `changelog/`, which the update check's `homepage` points to.
- **Shared pages:** the download page and the changelog keep their place in every docs version, but every version shows their newest content: in a version older than `latest`, the page loads the same page from `latest` when it opens. The newest Scoreline version for each Minecraft version comes from `update.json` at the site root, which knows every Minecraft version while `master` knows only the newest. Without JavaScript a page shows the content it was built with.
- The **changelog** opens at the newest entry of the docs version it is visited from; newer entries stay above it. An address with its own anchor opens there instead.
- The install page says that NeoForge's update check contacts the docs site at every game start, and how to turn it off in NeoForge's own config.
- The docs for a version are part of that version being done.
- The pages name no version planned for a feature that does not exist yet, as plans change; they say "not yet" or "a later version". Only v1.0 is named, for what is promised from then on.

**By version**

| Step | Docs added |
| --- | --- |
| v0.3 | Site skeleton, install page, download page, player page, `update.json` |
| v0.4 | Client and server configuration; the shared pages move to the site's root and the TAB list under Features |
| v0.5 | Choosing columns with the stat picker |
| v0.6 | Developer guide and Javadoc |
| v0.7 | Stat modes, choosing who sees your stats; columns per server or world, and where the config files lie; for admins, that a mode does not cover an API stat that reads other stats |
| v0.8 | Storage and retention; graph screen guide |
| v0.9 | Graph screen guide: selecting players and hover |
| v0.10 | Privacy for history, allowed players |
| v0.11 | Commands and permissions for changing server settings |
| v0.12 | Polish pass for the public launch |
| v0.13 | The Tags tab; combined stats in the developer guide |
| v0.14 | Storage sizing from measured figures; upgrade notes if the layout changes |

## Publishing and visibility

The project title carries the search words, and the mod ID stays short.

| Item | Value |
| --- | --- |
| Brand name | Scoreline |
| Project title (until graphs exist) | Scoreline – Player Stats in the Tab List |
| Project title (from v0.8) | Scoreline – Player Stats, Leaderboard & Graphs |
| Mod ID and URL slug | `scoreline` |
| Summary (v0.3 and v0.4, fixed columns) | Shows playtime and deaths for every online player right in the TAB list. Server-friendly, with more statistics and configurable columns to come. |
| Summary (from v0.5, once columns can be chosen) | Shows playtime, deaths and any other statistic for every online player right in the TAB list. Configurable columns, server-friendly, with an API for other mods. |

Licence: MIT for the mod and the API jar.

The CurseForge project is created during v0.3, so the mod can be used in a CurseForge modpack and tested on a real server early. New projects and files pass CurseForge's review before they appear, so a few days should be allowed for the first upload. Until v0.12 the project page states clearly that the mod is in early testing, also while it is a beta.

- Publish on CurseForge and Modrinth with the same name and summary.
- Choose fitting categories (utility, server utility, multiplayer or social).
- The first gallery image shows the TAB list with stat columns.
- Set loader and Minecraft version tags correctly on every file.
- Update quickly after new Minecraft releases.

The name was checked on both sites on 11 November 2026 and was free.

**Logo (v0.3)**

The logo is seen first in store search lists, where it competes with other mod icons (CurseForge shows it at about 132 px, Modrinth at about 100 px). It is designed for those sizes; the in-game icon only has to be recognizable as the same logo.

- **Picture:** a dark tile drawn like a Minecraft menu panel: square corners, a light edge top and left, a dark edge bottom and right, a faint blocky grain. On it, three straight-segment lines with square ends and sharp corners, no shading and no area below them, like a stat chart of three players. The green line is the leader: it starts lowest and climbs past the second line, which led early, peaked and fell back. The two other lines are grey. Every line ends in a small square; the leader's square has two fading square rings around it, like a pulse.
- **Why:** one core idea with one focal point (the leader's end point), few shapes, and a shape that tells "players compared over time", which is what Scoreline shows. The square ends and the panel give it a Minecraft look without using Minecraft's textures, and set it apart from generic stock-chart icons.
- **Files:** the SVG master and a small version for 32 px and below, which may drop the rings and the grey lines if they no longer read. Both sit with the docs site's files, which shows the master itself. PNG exports from them are committed only where a PNG is required: the mod list's square icon (`iconFile`) from the small version, the master as the banner of the mod's details (`bannerFile`), and the docs site's favicon. The CurseForge and Modrinth avatars are exported when they are uploaded and are not kept in the repository.
- **Rules:** our own drawing only, no Minecraft textures or logos (CurseForge requires original artwork). The maintainer checks the final logo at full size before the first upload.
- **Research behind it:** simple icons with one core idea and few shapes are the easiest to recognize ([Apple HIG, app icons](https://developer.apple.com/design/human-interface-guidelines/app-icons)); recognizing the shape and understanding its meaning are separate, and next to a title in a store the shape matters most ([NN/g, icon usability](https://www.nngroup.com/articles/how-to-test-digital-icons/)); visual complexity is the main predictor of how long people need to find an icon ([Smythwood](https://ninercommons.charlotte.edu/record/1268/files/Smythwood_uncc_0694D_12238.pdf)), and distinctiveness is one of the main characteristics of an icon ([McDougall et al.](https://pmc.ncbi.nlm.nih.gov/articles/PMC4577531)).

## Open points

Two design questions are open. The other points can only be answered while building.

- [ ] What a player sees for a chosen column whose stat has the mode Off (decided with v0.7's plan). Either it counts as a stat the server lacks: left out of the TAB list, marked yellow in the settings, and not counted when the list shows to a player alone. Or it is handled separately, so the player learns why a stat they know, such as `minecraft.mined:minecraft.diamond_ore`, is missing: the server has it but does not share it.
- [ ] Whether combined stats are recorded as their own series, rebuilt from their inputs' tiles, or some of each (see Combined stats; decided with v0.13's plan, when the graphs exist).

**Decided**

- [x] Whether Scoreline shows the TAB list where vanilla hides it (decided before the v0.3 plan). Vanilla 26.3 (`Hud.extractTabList`) draws no list while TAB is held if the game runs its own server, at most one player is listed, and no scoreboard objective is in the list slot. At first Scoreline kept that rule. Changed in v0.6: its view also shows there if there are stat columns to show, and the client asks for stats only while it is shown (see TAB view).

**To verify technically**

- [ ] Whether the MultiLoader Template and NeoForge's game-test framework are ready for 26.3 (v0.1).
- [x] Minecraft's size limit for a single payload, against the 150 KB tile estimate (v0.2). The vanilla 26.3 code has 1,048,576 bytes to the client and 32,767 bytes to the server. NeoForge 26.3 splits larger registered payloads automatically (`GenericPacketSplitter`), but only when both sides run NeoForge. A 150 KB tile fits in one clientbound payload; requests to the server must stay under 32 KB. Fabric API splits a payload only when it is registered with `PayloadTypeRegistry.registerLarge` and a maximum size; whether the hello needs that is decided with the Fabric build (v0.12).
- [ ] spark's CurseForge project ID and a file for 26.3, and that ModDevGradle's `localRuntime` keeps it out of the published metadata (v0.2).
- [x] Whether game-test mock players can send Scoreline's payloads to the server, for the game tests (v0.2). Not with Minecraft's own mock players: none of them has a connection with negotiated channels. A mock player whose `Connection` sits in a Netty `EmbeddedChannel` and is set up with NeoForge's `NetworkRegistry.configureMockConnection` before it joins can send and receive them, as Java objects without encoding. NeoForge's own `testframework` does the same.
- [ ] Whether Jazzer runs with the vanilla classes on `common`'s test classpath (v0.2).
- [ ] Tooling for the client startup check on NeoForge and Fabric, including joining a server automatically (for example `--quickPlayMultiplayer`) and running on the Linux build machine without a screen (v0.3). NeoForge, answered in v0.3: ModDevGradle's own client run with `--quickPlayMultiplayer` joins the server; a client-only subscriber in its own source set, active only when the run sets its system property, holds TAB, takes the screenshot and quits; the modded servers are normal dedicated servers whose list is filled with mock players; the 26.3 server needs `white-list=false` besides `online-mode=false`, and the client needs the accessibility onboarding screen switched off and toasts cleared. On the Linux build machine the client runs under `xvfb-run` with Mesa's software OpenGL (`libgl1-mesa-dri`, `libglx-mesa0`); Minecraft 26.3 opens its window with SDL 3, which finds no fitting GLX visual on Xvfb and therefore uses EGL (`SDL_VIDEO_FORCE_EGL=1`, `libegl-mesa0`). Open: Fabric, with v0.12.
- [x] Where the mixin replaces vanilla's list: the call in `Hud.extractTabList` after vanilla's decision to show it, and how the client learns that the list is shown, for the request rule (v0.3). A MixinExtras `@WrapOperation` in `HudMixin` wraps the call to `PlayerTabOverlay.extractRenderState` in `Hud.extractTabList`, so vanilla still decides whether the list shows, except to a player alone in a world their own game runs (from v0.6): there a `@ModifyExpressionValue` on `Minecraft.isLocalServer()` in the same method lets it show if there are stat columns. The client counts the list as shown when the view drew a frame since the last client tick; vanilla's `visible` field is not used, because it keeps its last value while the HUD is hidden.
- [ ] The upload sizes and formats CurseForge and Modrinth accept for a project avatar (v0.3). CurseForge, answered in v0.3: the project form names no size, and a 400 px PNG was accepted. Open: Modrinth, with v0.12.
- [ ] Whether the publishing action supports 26.x versions, and how long CurseForge's review takes (v0.3). Answered in v0.3: `mc-publish` v3.3.2 supports NeoForge (from v3.3.0) and passes `26.3` through with `game-version-filter: none`; CurseForge knows `26.3` and `NeoForge` as game versions, and a file uploaded by API to a project under review waits in that review. Its `environment: client? | server?` sets CurseForge's `Client` and `Server` tags. Open: the review's duration, known after the first upload (about one business day in the maintainer's experience).
- [x] The format NeoForge 26.3 expects for `update.json` (`promos` keys, changelog sections, `homepage`), and how its update check is switched off (v0.3). As in NeoForge's docs (Update Checker): a `homepage`, `promos` with `<Minecraft version>-latest` and `-recommended`, and one object per Minecraft version mapping each mod version to its changelog. `versionCheck = false` in `config/fml.toml` switches the check off; `VersionChecker.startVersionCheck` then returns at once, for every mod, not only Scoreline.
- [x] How a page and a file at the docs site root, outside `mike`'s versioned folders, are deployed without being removed by the next docs deploy (v0.3). `mike` changes only its version folders, `versions.json` and the root redirect, and leaves other files on `gh-pages` alone (its README, "Deploying"). `update.json` is therefore committed to the root of `gh-pages` directly, by the docs workflow's job after each release's deploy.
- [x] YACL 3.9.7 class and method names, and how YACL is referenced from the `common` module (v0.4). YACL publishes one jar per loader (`dev.isxander:yet-another-config-lib:3.9.7+26.3-neoforge` and `-fabric` on `https://maven.isxander.dev/releases`) and no loader-neutral one; its mod ID is `yet_another_config_lib_v3`. Its config storage (`ConfigClassHandler`) is not used, see Configuration. The screen is built with `YetAnotherConfigLib.createBuilder()`, `ConfigCategory`, `Option` and the controller builders in `dev.isxander.yacl3.api.controller`; how `common` compiles against it is decided in the v0.4 plan.
- [x] What NeoForge fires on the client when a proxy (for example Velocity) moves the player to another backend server, and whether a modded-to-vanilla switch leaves the old hello in place, so the client keeps sending requests to a server without the mod (v0.4, when hellos start to repeat). The proxy sends the client back into the configuration phase (`ClientPacketListener.handleConfigurationStart`), which does not call `Minecraft.disconnect`, so NeoForge 26.3 fires no `ClientPlayerNetworkEvent.LoggingOut`; the next login packet fires `LoggingIn` again (`ClientPacketListener.handleLogin`). The channels are negotiated again in the configuration phase, so no request reaches a vanilla server, but the old hello would stay and the list would keep the old server's stat columns. The client therefore forgets the hello at `LoggingIn` too. The server sends the hello from `PlayerLoggedInEvent`, after the login packet, so it always arrives after that reset.
- [x] YACL button options that open the stat picker screen (v0.5). Not needed: from v0.5 Scoreline draws its own settings screen (see Configuration).
- [x] Whether the hello should carry the refresh interval in milliseconds (decided for v0.4): yes, as a field appended to the hello (protocol version 2), so the settings, the budget and the client all use milliseconds and intervals below a second are possible. The seconds stay for clients before v0.4, which sends the interval twice. With v1.0 the seconds go (see Changes due with v1.0).
- [ ] `ServiceLoader` registration across separate mods on NeoForge and Fabric, with a small test mod (v0.6).
- [x] Reading a mod's language file for any language from its jar, on a dedicated server (decided for v0.6): through the server's own resource packs, as NeoForge reads the English ones there (`LanguageHook.loadLanguage`). Every mod's jar is one of these packs, and each pack also gives its client files when it is asked directly, with Minecraft's classes only. Not through the provider's own class, which finds only the files of its own jar. Fabric is checked with v0.12.
- [ ] Maven Central: registering the group, signing in the Publish workflow, and publishing with Gradle (v0.6).
- [ ] The hook for stat changes in 26.3 and its mapping names (v0.11).
- [ ] The permission check on Fabric (v0.12). Fabric has no built-in permission API; the common choice is lucko's `fabric-permissions-api`, a separate dependency. Without it, the defaults (operators and the owner) apply.
- [ ] Storage estimates against real data, including the cost of the start values (v0.8).
- [ ] The wording of the OpenTelemetry data model on resets, unknown start times and gaps, and that Gorilla stores a block's first value in full, before the spec cites them as fact (v0.8).
- [x] Whether Minecraft names its tags in 26.3 (checked for v0.13). Vanilla's `en_us.json` has no `tag.` key; NeoForge 26.3 ships English names for 417 of its convention tags in `assets/c/lang/en_us.json`, keyed `tag.<registry>.<namespace>.<path with dots>`.
- [ ] Whether the Fabric jar runs on Quilt unchanged, with its mixins and payloads, and how the smoke test installs a Quilt server (v0.12).
- [ ] Whether CurseForge accepts several files with the same version for different loaders and Minecraft versions, uploaded at different times (v0.12). Modrinth does: JEI's Fabric and NeoForge files share one version number.
- [ ] Whether every tool in the release flow accepts a `+` in tags and branch names: git-cliff, `gh`, the workflow filters and the docs' links (v0.12).
- [ ] Whether a Fabric or Quilt client can join a NeoForge server with Scoreline on both sides, and the other way round, and what it then shows (v0.12).
- [ ] Whether Fabric API names the convention tags as NeoForge does (v0.12, for v0.13). If not, the Tags tab on Fabric shows only tags that some mod names.

## References

The design borrows from published work on time-series storage and interactive visualization.

| Source | Used for |
| --- | --- |
| [Gorilla: A Fast, Scalable, In-Memory Time Series Database](http://www.vldb.org/pvldb/vol8/p1816-teller.pdf) (Pelkonen et al., VLDB 2015) | Difference encoding; preferring availability over small data loss |
| [M4: A Visualization-Oriented Time Series Data Aggregation](http://www.vldb.org/pvldb/vol7/p797-jugel.pdf) (Jugel et al., VLDB 2014) | Reducing data to what the graph's pixels can show; minimum, maximum, first, last per span |
| [The Log-Structured Merge-Tree](https://link.springer.com/article/10.1007/s002360050048) (O'Neil et al., 1996) | Buffer, append, pack in the background |
| [Dynamic Prefetching of Data Tiles for Interactive Visualization](http://dx.doi.org/10.1145/2882903.2882919) (Battle et al., SIGMOD 2016) | Tiles and prefetching |
| [The Effects of Interactive Latency on Exploratory Visual Analysis](https://idl.uw.edu/papers/latency) (Liu and Heer, 2014) | The 500 ms target; panning before zooming |
| [Privacy by Design: The 7 Foundational Principles](https://www.ietf.org/slides/slides-privacyws-privacy-by-design-the-seven-foundational-principles-00.pdf) (Cavoukian) | Privacy defaults and transparency |
| [Prometheus query functions](https://prometheus.io/docs/prometheus/latest/querying/functions/) | Counter and gauge; its reset rule is deliberately not taken over |
| [OpenTelemetry metrics data model](https://opentelemetry.io/docs/specs/otel/metrics/data-model/) | Start time of a running total; "unknown start" for baselines and decreases; explicit markers for missing data |
| [Compressing Relations and Indexes](https://minds.wisc.edu/items/121f3d51-f581-4a2d-901d-fb85f798043e) (Goldstein, Ramakrishnan and Shaft, ICDE 1998) | A reference value per block ("frame of reference"): start values per tile |
| [Thanos compactor documentation](https://github.com/thanos-io/thanos/blob/main/docs/components/compact.md) | Why tiles must not depend on other tiles when each level has its own retention |
| *Designing Data-Intensive Applications* (Kleppmann) | Dictionary encoding, column layout, append-only logs |
| *Java Concurrency in Practice* (Goetz) | One owner thread for the history data |
| [Software Microbenchmarking in the Cloud. How Bad is it Really?](https://research.chalmers.se/en/publication/?id=511491) (Laaber, Scheuner and Leitner, EMSE 2019) | Comparing versions side by side on one machine instead of storing numbers over time |
| [Coverage Is Not Strongly Correlated with Test Suite Effectiveness](https://doi.org/10.1145/2568225.2568271) (Inozemtseva and Holmes, ICSE 2014) | Mutation testing next to the coverage gate |
| [A Survey on Load Testing of Large-Scale Software Systems](https://www.eecs.yorku.ca/~zmjiang/publications/tse2015_jiang.pdf) (Jiang and Hassan, TSE 2015) | What a load test is for: problems that only appear under load, not only speed; why the load test was left out |
| [Meterstick: Benchmarking Performance Variability in Cloud and Self-hosted Minecraft-like Games](https://www.arxiv.org/abs/2112.06963) (Eickhoff, Donkervliet and Iosup, ICPE 2023) | Tick time varies widely on shared machines, so it is not compared automatically |
| [JEP 520: JFR Method Timing & Tracing](https://openjdk.org/jeps/520) (JDK 25) | Counting and timing chosen methods without code in the mod |
| RRDtool | Several resolutions of the same data with retention |
