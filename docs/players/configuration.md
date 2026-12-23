# Client configuration

These settings live in `config/scoreline-client.json` in your game folder; [config files](../config-files.md) says how Scoreline reads and writes it. The server's settings are on the [server configuration](../admins/configuration.md) page.

## The settings screen

Open it from the mod list: **Mods → Scoreline → Config**, in the main menu or in the pause menu. The screen has a tab per area; so far there is the **General** tab, and the **Server** tab while you host a world (see below).

![The settings screen's General tab: the settings with the stat columns opened, and the description panel beside them](../assets/settings-screen.png)

- **Description:** the panel on the right describes the setting you point at: what it does, an example of the chosen value where there is one, its default, the version it arrived in and its key in the file. The button beside its name opens the setting on this site. In a narrow window there is no panel, and the description appears as a tooltip.
- **Reset:** the arrow button at the end of a row sets that setting back to its default.
- **Search:** type part of a setting's name, description, key or version. Each tab's title shows how many settings match there. The button at the end of the field clears the search.
- **Save:** changes take effect when you press **Save**, which shows how many there are; until then, a changed setting and its tab are marked with an asterisk, such as *Time format\**. Save keeps the screen open.
- **Done** (or Escape) leaves the screen. With unsaved changes it first asks whether to save them, discard them or keep editing.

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

The settings screen's description panel shows the chosen format with an example of one hour and thirty minutes.

<!-- generated timeFormat -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Time format | `timeFormat` | `labeled` (Labeled) | `labeled` (Labeled), `digital` (Digital), `decimal` (Decimal) | v0.4 |

<!-- /generated -->

## Column headers { #headerStyle }

How the header of an item, block or mob column names its stat. General stats, such as *Jumps*, always show their name. Some that a mod adds also have a type, such as *Wizards: Reputation*, and follow this setting too.

- **Icon, name and type** shows everything: the diamond ore icon, then *Diamond Ore: Times Mined*.
- **Name and type** leaves the icon out.
- **Icon and type** shows the icon, then *Times Mined*. It is the narrowest, so the header more often fits its column and need not scroll.

Minecraft's mob stats, and blocks without an item, have no icon, so they always show name and type. A general stat or a mob's stat from a mod may have an icon, which the two styles with icons show. The TAB list page has [a picture of each style](../features/tab-list.md#column-headers).

<!-- generated headerStyle -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Column headers | `headerStyle` | `icon_name_and_type` (Icon, name and type) | `icon_name_and_type` (Icon, name and type), `name_and_type` (Name and type), `icon_and_type` (Icon and type) | v0.5 |

<!-- /generated -->

## Stat columns { #statColumns }

Which stats the TAB list shows as columns, from left to right. In the settings screen, click **Stat columns** to open the group with one button per column; [choosing columns](../features/choosing-columns.md) explains it.

In the file, the setting is one list with a [stat ID](#stat-ids) per column. An empty ID, `""`, leaves its column empty and the others in their places. A shorter list is filled up with empty columns, and of a longer one only the first six count.

<!-- generated statColumns -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Stat columns | `statColumns` | `["minecraft.custom:minecraft.play_time","minecraft.custom:minecraft.deaths","","","",""]` | a list of 6 stat IDs such as `minecraft.custom:minecraft.play_time`, each at most once; an empty ID leaves its column empty | v0.5 |

<!-- /generated -->

### Stat IDs

You need these only to edit the file by hand. The simplest way to an ID is to pick the stat in the settings screen and save: the file then holds it.

| Stat | ID | Example |
| --- | --- | --- |
| Minecraft's, general | `minecraft.custom:<stat>` | `minecraft.custom:minecraft.jump` |
| Minecraft's, about an item, block or mob | `minecraft.<type>:<object>`, with the type `mined`, `broken`, `crafted`, `used`, `picked_up`, `dropped`, `killed` or `killed_by` | `minecraft.mined:minecraft.diamond_ore` |
| In Minecraft's statistics, from a mod | `minecraft.custom:<mod ID>.<stat>`, or `<mod ID>.<type>:<object>` for a type of its own | `minecraft.custom:examplemod.gems_polished` |
| From a mod through [Scoreline's API](../features/mod-stats.md), general | `<mod ID>:<stat>` | `examplemod:balance` |
| From a mod through Scoreline's API, about an item, block or mob | `<mod ID>.<stat>:<object>` | `examplemod.times_sold:minecraft.bread` |

After the colon, Minecraft's ID of the statistic, item, block or mob has a dot in place of its own colon: `minecraft.bread`. Without that first `minecraft.`, as in `minecraft.mined:diamond_ore`, the ID names no stat.

A column whose ID neither your game nor the server knows is left out of the TAB list. The ID stays in the file, and while you are on a server with Scoreline, the log names it in a warning.

## Hosting a world: the Server tab

In singleplayer, and while you host a LAN world, your game runs its own server. The settings screen then also shows the **Server** tab with that server's settings. A change there takes effect when you save, and reaches your LAN guests too. The [server configuration](../admins/configuration.md) explains each of them.

On someone else's server, LAN worlds included, you see only your own settings.
