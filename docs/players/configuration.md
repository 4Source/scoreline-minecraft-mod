# Client configuration

These settings live in `config/scoreline-client.json` in your game folder; [config files](../config-files.md) says how Scoreline reads and writes it. The server's settings are on the [server configuration](../admins/configuration.md) page.

## The settings screen

Open it from the mod list: **Mods → Scoreline → Config**, in the main menu or in the pause menu. The screen has a tab per area; so far there is the **General** tab, and the **Server** tab while you host a world (see below).

The settings screen needs [YACL (Yet Another Config Lib)](https://docs.isxander.dev/yet-another-config-lib), an optional download. Without it Scoreline works the same, the Config button stays disabled, and you change the settings by editing `config/scoreline-client.json` while the game is closed.

## Time format { #timeFormat }

How time stats, such as the playtime, are written in the TAB list.

- **Labeled** writes whole units, each with its letter, and switches to larger units as the time grows: hours, minutes and seconds below a day, days and hours below a year, then years and days.
- **Digital** writes the time as a stopwatch does. The hours keep counting past a day, so it never shows days or years.
- **Decimal** writes the largest unit with two decimals, as Minecraft's statistics screen does.

| Time | Labeled | Digital | Decimal |
| --- | --- | --- | --- |
| 45 seconds | `00 h 00 m 45 s` | `00:00:45` | `0.75 min` |
| 1 hour 30 minutes | `01 h 30 m 00 s` | `01:30:00` | `1.50 h` |
| 1 day 4 hours 5 minutes 6 seconds | `1 d 04 h` | `28:05:06` | `1.17 d` |
| 30 days | `30 d 00 h` | `720:00:00` | `30.00 d` |
| 2 years 147 days | `2 y 147 d` | `21,048:00:00` | `2.40 y` |

The settings screen shows each choice with its example for one hour and thirty minutes.

<!-- generated timeFormat -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Time format | `timeFormat` | `labeled` (Labeled) | `labeled` (Labeled), `digital` (Digital), `decimal` (Decimal) | v0.4 |

<!-- /generated -->

## Column headers { #headerStyle }

<!-- generated headerStyle -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Column headers | `headerStyle` | `icon_name_and_type` (Icon, name and type) | `icon_name_and_type` (Icon, name and type), `name_and_type` (Name and type), `icon_and_type` (Icon and type) | v0.5 |

<!-- /generated -->

## Stat columns { #statColumns }

<!-- generated statColumns -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Stat columns | `statColumns` | `["minecraft.custom:minecraft.play_time","minecraft.custom:minecraft.deaths","","","",""]` | a list of 6 stat IDs such as `minecraft.custom:minecraft.play_time`, each at most once; an empty ID leaves its column empty | v0.5 |

<!-- /generated -->

## Hosting a world: the Server tab

In singleplayer, and while you host a LAN world, your game runs its own server. The settings screen then also shows the **Server** tab with that server's settings. A change there takes effect at once and reaches your LAN guests too. The [server configuration](../admins/configuration.md) explains each of them.

On someone else's server, LAN worlds included, you see only your own settings.
