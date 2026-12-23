# Stats from mods

Mods can add their own stats to the TAB list, such as a money balance, completed quests or a reputation. You [choose them as columns](choosing-columns.md) like Minecraft's statistics.

## What you need

| Where | What it needs |
| --- | --- |
| Server | Scoreline v0.6 or newer, and the mod with the stats |
| Player who wants to see the stats | Scoreline v0.6 or newer; the mod is not needed |
| Player without Scoreline | Nothing |

In singleplayer your game is also the server, so it needs both.

There is nothing to set up: once the mod is on the server, its stats are in every player's stat picker, with the mod's name at the right end of the row. On a server without the mod they are missing, and a column that shows one is left out until you are back on a server that has it.

!!! warning "Every player can see these stats"

    As with Minecraft's statistics, every player with Scoreline can show a mod's stat for every online player. There is no way yet for a server admin to hide single stats.

## How they look

- **General stats** have a name of their own, such as *Balance*, some also a type, such as *Wizards: Reputation*.
- **Stats about items, blocks and mobs** are listed below that item, block or mob, such as *Bread: Times Sold*.
- **Values** are written the way the mod chose: as a number, with decimals, as a time in your [time format](../players/configuration.md#timeFormat) or as a distance. Numbers may have a unit, such as `12.50 coins` or `$3`. "–" stands for a player who has no value, such as no account in a mod's bank.

The names are in your language if the mod has a translation for it, otherwise in English.

## Which mods have stats

Two kinds of mods add stats:

- Mods that use Scoreline's API. Scoreline's [CurseForge page](https://www.curseforge.com/minecraft/mc-mods/scoreline) lists those that told us.
- Mods that add to Minecraft's own statistics. Their stats show in Scoreline without anything made for it, also in versions before v0.6. But for these, players need the mod too.

Do you make a mod? [Add your own stats](../developers/getting-started.md).
