# Choosing columns

The TAB list shows up to six stat columns, and you choose each one from every statistic Minecraft has, including those other mods add to Minecraft's statistics, and from the [stats the server's mods add to Scoreline](mod-stats.md). The choice is yours alone: other players keep their own columns.

## The stat columns

You choose columns while you are in a world or on a server, not from the main menu: only then does the game know its items.

1. Open the [settings screen](../players/configuration.md#the-settings-screen) from the pause menu: **Mods → Scoreline → Config**.
2. On the **General** tab, click **Stat columns**. The group opens and shows a button per column, from the list's left column at the top to its right one at the bottom. Another click folds it again.
3. Click a column's button and pick a stat.
4. Press **Save**. The next time you hold TAB, the list shows your columns.

![The General tab with the stat columns opened](../assets/settings-screen.png)

The arrow button beside a column sets it back to its default: play time for the first, deaths for the second, and nothing for the others. A column that shows *None* does not appear in the list.

A button with yellow text shows a stat that this server does not have, for example one of a mod from another server. The button then shows the stat's [ID](../players/configuration.md#stat-ids), since your game does not know its name, and the TAB list leaves the column out. Your choice stays, so the column is back on a server that has the stat.

## The stat picker

![The stat picker searched for "Time": a grey bar at a stat that another column shows, and a mod's name at the right end of its stat](../assets/stat-picker.png)

The picker has three tabs:

| Tab | Its stats |
| --- | --- |
| General | Play time, deaths, jumps, distances and everything else that counts no item or mob |
| Items | Per item and block: mined, broken, crafted, used, picked up, dropped, and what mods count for them |
| Mobs | Per mob: killed, killed by, and what mods count for them |

Each tab is sorted by name, with the stats of mods among Minecraft's.

- **Items and mobs open:** a row with an arrow holds several stats. Click it to show them, then pick one.
- **Current stat:** a white bar marks the stat the column shows now.
- **Stats of other columns:** a grey bar marks a stat that another column already shows. A closed item or mob has the bar of the stats it hides; white comes before grey.
- **Mods:** the name at the right end of a row is the mod that the stat, item, block or mob comes from. Minecraft's own have none.
- **Clear column** leaves the column empty, and **Cancel** or Escape changes nothing.

### Search

Type any part of a stat's name, its type, its ID or the name of its mod, in any order: `diamond mined` and `mined diamond` find the same stats. You may leave letters out, but a wrong letter finds nothing. Each tab's title shows how many of its rows match, best matches come first, and an item opens by itself when the search names one of its types.

## Changing the order

Two columns never show the same stat. If you pick a stat that another column already shows, the two columns swap. So to move a stat to the first column, pick it there. Resetting a column swaps in the same way.
