**A leaderboard in your TAB list.** Scoreline shows playtime, deaths and any other statistic for every online player, right next to their name. Hold TAB and compare.

> **Beta:** Scoreline is in early testing. Please report problems in the [issue tracker](https://github.com/4Source/scoreline-minecraft-mod/issues).

## What you get

- **Up to six columns of your choice.** Pick from every statistic Minecraft has: general ones such as jumps or distance walked, and the stats of each item, block and mob, such as diamond ore mined or zombies killed. Every player chooses their own.
- **A stat picker with search.** Type part of a name and pick the stat. Picking one that another column already shows swaps the two.
- **A list that scrolls.** Turn the mouse wheel while you hold TAB to see every player, also on a full server.
- **The player list you know.** Order, team colours, ping, scoreboard objectives and the server's header and footer stay as in Minecraft.
- **Your style.** Choose how times are written (`01 h 30 m 00 s`, `01:30:00` or `1.50 h`) and how column headers look.
- **Everything in the game.** The settings screen opens from the mod list: **Mods → Scoreline → Config**. No other mod is needed.

## Where to install it

| Installed on | What players see |
| --- | --- |
| Server and client | The TAB list with stat columns |
| Server only | Players without Scoreline see the normal list |
| Client only | Scoreline's list without stat columns, since the server sends no stats |

Players without Scoreline can join a server that has it, and the other way round.

## For server admins

It works without any setup. Players' games ask for stats only while they hold TAB, and the server limits how often, once a second by default. You can change that in the [server configuration](https://4source.github.io/scoreline-minecraft-mod/latest/admins/configuration/). Players with Scoreline can see any statistic of every online player.

## Good to know

- Scoreline draws its own player list, so changes other mods make to Minecraft's list, such as ping numbers, do not appear in it.
- Alone in a singleplayer world there is no list, as in Minecraft.

## Planned

- An API, so other mods can add their own stats
- Control for server admins over which stats are shared
- History graphs that compare players over the whole lifetime of a server

## More

[Documentation](https://4source.github.io/scoreline-minecraft-mod/latest/) · [Choosing columns](https://4source.github.io/scoreline-minecraft-mod/latest/features/choosing-columns/) · [Common issues](https://4source.github.io/scoreline-minecraft-mod/latest/common-issues/) · [Changelog](https://4source.github.io/scoreline-minecraft-mod/latest/changelog/) · [Source code](https://github.com/4Source/scoreline-minecraft-mod)
