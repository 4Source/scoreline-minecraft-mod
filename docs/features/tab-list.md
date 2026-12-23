# The TAB list

Hold TAB (or the key you chose for "List Players") and Scoreline shows its own player list in place of Minecraft's. It looks and sorts like Minecraft's list, with stat columns between each player's name and their ping.

![The TAB list with six stat columns, scrolled down a few rows, with the scroll bar at its right edge](../assets/tab-view.png)

## What it shows

- **Stat columns:** up to six, which [you choose](choosing-columns.md) from all of Minecraft's statistics and those the server's mods add; *Time Played* and *Number of Deaths* until you do. Time is written in the time format you chose in the [client configuration](../players/configuration.md#timeFormat): labeled (`01 h 30 m 00 s`) by default, digital (`01:30:00`) or decimal (`1.50 h`, as on Minecraft's statistics screen). Damage has one decimal (`1,234.5`). Distances and all other values are written as on the statistics screen.
- **Stats from mods:** a stat that a [mod adds to Scoreline](mod-stats.md) is written the way the mod chose, also with a unit, such as `12.50 coins`.
- **Header row:** the stat names above their columns, see [column headers](#column-headers). It stays at the top while you scroll. A scoreboard objective shown in the list gets its display name as a heading too, if the server gave it one.
- **Scoreboard objective:** shown right after the name, as a number or as hearts, as in Minecraft's list. Players without a score, and spectators, show none.
- **Up to date:** while the list is open, the values are refreshed at the interval the server sets, once a second by default. A column shows "–" until the first values arrive, for a stat the server sends no value for, and for a player who has no value, such as no account in a mod's bank.
- **Everything else as in Minecraft:** the server's header and footer, team colours, display names, ping, player heads (only on servers in online mode) and the order of the players, spectators last.

On a server without Scoreline the list has no stat columns.

## Column headers

A general stat has its own name, such as *Jumps*; one from a mod may also have a type, such as *Wizards: Reputation*. The stat of an item, block or mob is named by what it counts and how, such as *Diamond Ore: Times Mined*. You choose how these headers look with the [column headers](../players/configuration.md#headerStyle) setting:

**Icon, name and type** (the default)

![Headers "Diamond Ore: Times Mined" after the block's icon, and "Zombie: Killed"](../assets/header-icon-name-and-type.png)

**Name and type**

![Headers "Diamond Ore: Times Mined" without an icon, and "Zombie: Killed"](../assets/header-name-and-type.png)

**Icon and type**, the narrowest

![Headers "Times Mined" after the diamond ore's icon, and "Zombie: Killed"](../assets/header-icon-and-type.png)

Minecraft's mob stats, and blocks without an item such as fire, have no icon, so their headers always show name and type. A mod can give its general stats and its mob stats an icon, which then shows in the two styles with icons.

## Many players and small screens

The list has at most 20 rows and never draws over the edge of the screen. If not all players fit, turn the mouse wheel while you hold TAB: the list scrolls one player per step, and the scroll bar at its right edge shows where you are. While the list is shown, the wheel does not change your hotbar slot.

Nothing is squeezed: a name or heading too long for its column scrolls slowly back and forth instead. If the screen is too narrow for every column, columns are left out from the right.

## When it does not show

Alone in a singleplayer world, or on a LAN world nobody has joined yet, the list shows as long as you have [chosen](choosing-columns.md) at least one stat column. With no columns and no scoreboard objective in the list, there is no list at all, as in Minecraft.

## Other mods

Changes other mods make to Minecraft's player list, such as ping numbers or other styling, do not appear in Scoreline's list.
