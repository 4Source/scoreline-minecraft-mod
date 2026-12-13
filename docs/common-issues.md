# Common issues

What you might run into, why it happens and what to do. Something missing or not solved here? Report it in the [issue tracker](https://github.com/4Source/scoreline-minecraft-mod/issues).

## Holding TAB shows nothing

**Cause:** alone in a singleplayer world, with no scoreboard objective in the list, Minecraft shows no player list, and neither does Scoreline.

**Fix:** none needed; the list appears as soon as a second player joins or an objective is shown in the list.

## The TAB list has no stat columns

**Cause:** the server does not have Scoreline. Your game then shows Scoreline's list without stat columns, since only the server knows every player's stats.

**Fix:** ask the server's admin to [install](install.md) Scoreline. In singleplayer and on a LAN world you host, your game is the server, so this does not happen there.

## The stats change only every now and then

**Cause:** the server sets how often your game asks for fresh stats while you hold TAB: once a second by default. Between two answers the list shows the last values.

**Fix:** none needed on your side. A server admin can shorten the [refresh interval](admins/configuration.md#refreshIntervalMillis).

## A column shows only "–"

**Cause:** the server sends no value for this stat. Either it does not know the stat, for example one of a mod that only your game has, or it runs a Scoreline older than v0.5, which answers only play time and deaths.

**Fix:** [choose another stat](features/choosing-columns.md) for the column, or ask the server's admin to update Scoreline. A "–" for a moment after you press TAB is normal: the first values are still on their way.

## A column is missing

**Cause:** the list is too wide for your screen, so columns are left out from the right. Or your game does not know the column's stat, for example because the mod it belongs to was removed; the log then has a warning with the stat's ID.

**Fix:** put the stats that matter most into the first columns, or choose the shorter digital or decimal [time format](players/configuration.md#timeFormat) or a smaller GUI scale. For an unknown stat, [choose another one](features/choosing-columns.md) or install its mod again.

## The stat columns' buttons are greyed out

**Cause:** you opened the settings screen from the main menu. The game knows its items only once you are in a world, and the stat picker needs them.

**Fix:** join a world or a server, then open the settings screen from the pause menu.

## The mouse wheel does not change the hotbar slot

**Cause:** while the TAB list is shown, the wheel [scrolls the list](features/tab-list.md#many-players-and-small-screens), also when all players fit.

**Fix:** release TAB, or use the number keys.

## The settings screen has no Server tab

**Cause:** the Server tab shows the settings of the server your game runs itself, so it appears only in singleplayer and while you host a LAN world.

**Fix:** on someone else's server, its admin changes the [server configuration](admins/configuration.md).

## A change in the config file is lost or ignored

**Cause:** Scoreline reads its files only when it starts, and saving in the settings screen writes the whole file. An edit made while the game ran is therefore ignored until the next start, or overwritten by the settings screen. A value Scoreline cannot use is replaced by an allowed one, in the file too, with a warning in the log.

**Fix:** close the game or stop the server, edit the file, start again, and check the log for a warning from Scoreline. The [config files](config-files.md) page has the rules.

## Another mod's changes to the player list are gone

**Cause:** Scoreline draws its own player list in place of Minecraft's, so what other mods change in Minecraft's list, such as ping numbers or styling, does not appear in it.

**Fix:** none yet; see [The TAB list](features/tab-list.md#other-mods).
