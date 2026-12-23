**A leaderboard in your TAB list.** Scoreline shows playtime, deaths and any other statistic for every online player, right next to their name. Hold TAB and compare.

> **Beta:** Scoreline is in early testing. If something looks wrong, check the [common issues](https://4source.github.io/scoreline-minecraft-mod/latest/common-issues/) first, and please report problems in the [issue tracker](https://github.com/4Source/scoreline-minecraft-mod/issues).

## What you get

- **Up to six columns of your choice.** Pick from every statistic Minecraft has: general ones such as jumps or distance walked, and the stats of each item, block and mob, such as diamond ore mined or zombies killed. Mods on the server can [add their own](https://4source.github.io/scoreline-minecraft-mod/latest/developers/getting-started/), such as a money balance. Every player [chooses their own](https://4source.github.io/scoreline-minecraft-mod/latest/features/choosing-columns/).
- **A stat picker with search.** Type part of a name and pick the stat; for a mod's stat, the picker names the mod. Picking one that another column already shows swaps the two.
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

It works without any setup. Players' games ask for stats only while they hold TAB, and the server limits how often, once a second by default. You can change that in the [server configuration](https://4source.github.io/scoreline-minecraft-mod/latest/admins/configuration/). Players with Scoreline can see any statistic of every online player, including those other mods add.

## Mods with Scoreline stats

<details>
<summary>Mods that add their own stats through Scoreline's API</summary>

No mod is listed yet. Do you make one? Follow the [guide](https://4source.github.io/scoreline-minecraft-mod/latest/developers/getting-started/) and post your mod in the [discussion](https://github.com/4Source/scoreline-minecraft-mod/discussions/34).

</details>

Other mods can show stats in the TAB list too, through Minecraft's own statistics. They work without any support for Scoreline and are not in this list.

## Planned

- Control for server admins over which stats are shared
- History graphs that compare players over the whole lifetime of a server
