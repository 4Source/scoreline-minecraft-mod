# Choosing columns

The TAB list shows up to six stat columns, and you choose each one from every statistic Minecraft has, including those other mods add to Minecraft's statistics. The choice is yours alone: other players keep their own columns.

## The stat columns

You choose columns while you are in a world or on a server, not from the main menu: only then does the game know its items.

1. Open the [settings screen](../players/configuration.md#the-settings-screen) from the pause menu: **Mods → Scoreline → Config**.
2. On the **General** tab, click **Stat columns**. The group opens and shows a button per column, from the list's left column at the top to its right one at the bottom. Another click folds it again.
3. Click a column's button and pick a stat.
4. Press **Save**. The next time you hold TAB, the list shows your columns.

![The General tab with the stat columns opened](../assets/settings-screen.png)

The arrow button beside a column sets it back to its default: play time for the first, deaths for the second, and nothing for the others. A column that shows *None* does not appear in the list.

## The stat picker

![The stat picker's General tab, with the column's current stat marked](../assets/stat-picker.png)

The picker has three tabs:

| Tab | Its stats |
| --- | --- |
| General | Play time, deaths, jumps, distances and everything else that counts no item or mob |
| Items | Per item and block: mined, broken, crafted, used, picked up, dropped |
| Mobs | Per mob: killed, and killed by |

- **Items and mobs open:** a row with an arrow holds several stats. Click it to show them, then pick one.
- **Current stat:** a white bar marks the stat the column shows now.
- **Numbers at the right end** of a row name the other columns that already show this stat, or one of the item's stats.
- **Clear column** leaves the column empty, and **Cancel** or Escape changes nothing.

### Search

Type any part of a stat's name, its type or its ID, in any order: `diamond mined` and `mined diamond` find the same stats. You may leave letters out, but a wrong letter finds nothing. Each tab's title shows how many of its rows match, best matches come first, and an item opens by itself when the search names one of its types.

## Changing the order

Two columns never show the same stat. If you pick a stat that another column already shows, the two columns swap. So to move a stat to the first column, pick it there. Resetting a column swaps in the same way.

## Stat IDs

In [`config/scoreline-client.json`](../config-files.md) the columns are the list `statColumns`, with one stat ID per column:

```json
"statColumns": [
  "minecraft.custom:minecraft.play_time",
  "minecraft.custom:minecraft.deaths",
  "minecraft.mined:minecraft.diamond_ore",
  "",
  "",
  ""
]
```

These are the names Minecraft's `/scoreboard objectives add` command uses for its statistics criteria: the type, a colon, then what is counted, with a dot in place of the colon in both IDs.

| Type | Counts | Example |
| --- | --- | --- |
| `minecraft.custom` | General stats | `minecraft.custom:minecraft.jump` |
| `minecraft.mined` | Blocks mined | `minecraft.mined:minecraft.diamond_ore` |
| `minecraft.broken` | Tools and armor worn out | `minecraft.broken:minecraft.iron_pickaxe` |
| `minecraft.crafted` | Items crafted | `minecraft.crafted:minecraft.bread` |
| `minecraft.used` | Items used | `minecraft.used:minecraft.ender_pearl` |
| `minecraft.picked_up` | Items picked up | `minecraft.picked_up:minecraft.diamond` |
| `minecraft.dropped` | Items dropped | `minecraft.dropped:minecraft.dirt` |
| `minecraft.killed` | Mobs you killed | `minecraft.killed:minecraft.zombie` |
| `minecraft.killed_by` | Deaths by a mob | `minecraft.killed_by:minecraft.creeper` |

A stat listed twice stays in the first of its columns; the later one is emptied, with a warning in the log. A column whose stat your game does not know, for example because its mod was removed, is left out of the TAB list.
