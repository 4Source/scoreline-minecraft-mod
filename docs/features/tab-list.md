# The TAB list

Hold TAB (or the key you chose for "List Players") and Scoreline shows its own player list in place of Minecraft's. It looks and sorts like Minecraft's list, with stat columns between each player's name and their ping.

![The TAB list with an objective column "Kills" and the two stat columns](../assets/tab-view.png)

## What it shows

- **Stat columns:** *Time Played* and *Number of Deaths*. Time is written in the time format you chose in the [client configuration](../players/configuration.md#time-format): labeled (`01 h 30 m 00 s`) by default, digital (`01:30:00`) or decimal (`1.50 h`, as on Minecraft's statistics screen). Choosing other columns comes in a later version.
- **Header row:** the stat names above their columns. A scoreboard objective shown in the list gets its display name as a heading too, if the server gave it one.
- **Scoreboard objective:** shown right after the name, as a number or as hearts, as in Minecraft's list. Players without a score, and spectators, show none.
- **Up to date:** while the list is open, the values are refreshed at the interval the server sets, once a second by default. A column shows "–" until the first values arrive.
- **Everything else as in Minecraft:** the server's header and footer, team colours, display names, ping, player heads (only on servers in online mode) and the order of the players, spectators last.

On a server without Scoreline the list has no stat columns.

## Many players and small screens

The list has at most 20 rows and never draws over the edge of the screen. If not all players fit, the last row says how many more there are, for example "+26 more". Scrolling through the list comes in a later version.

Nothing is squeezed: a name or heading too long for its column scrolls slowly back and forth instead. If the screen is too narrow for every column, columns are left out from the right.

## When it does not show

The list shows exactly when Minecraft's would. Alone in a singleplayer world, with no scoreboard objective in the list, there is no list at all, as in Minecraft.

## Other mods

Changes other mods make to Minecraft's player list, such as ping numbers or other styling, do not appear in Scoreline's list.
