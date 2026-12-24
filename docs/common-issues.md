# Common issues

What you might run into, why it happens and what to do. Something missing or not solved here? Ask in the [Q&A discussions](https://github.com/4Source/scoreline-minecraft-mod/discussions/categories/q-a), or report a bug in the [issue tracker](https://github.com/4Source/scoreline-minecraft-mod/issues).

## Holding TAB shows nothing

You are alone in your own world and have no stat columns, or only columns whose stats neither your game nor its mods have, such as those of a mod you removed. With no scoreboard objective in the list either, Minecraft shows no player list, and neither does Scoreline.

!!! success "Fix"

    [Choose at least one stat column](features/choosing-columns.md).

## The TAB list has no stat columns

The server does not have Scoreline. Your game then shows Scoreline's list without stat columns, since only the server knows every player's stats.

!!! success "Fix"

    Ask the server's admin to [install](install.md) Scoreline. In singleplayer and on a LAN world you host, your game is the server, so this does not happen there.

## A column shows only "–"

The server sends no value for this stat. Either it does not know the stat, for example one of a mod that only your game has, or it runs a Scoreline older than v0.5, which answers only play time and deaths. If the stat comes from a mod on the server, that mod may have failed: Scoreline then switches the stat off until the server restarts, and the server's log has a warning such as `Stat examplemod:balance of the mod examplemod failed and is switched off until the server restarts`, followed by the error.

!!! success "Fix"

    [Choose another stat](features/choosing-columns.md) for the column, or ask the server's admin to update Scoreline. For a failed stat, the admin can report the error from the log to that mod's author and restart the server. A "–" for a moment after you press TAB is normal: the first values are still on their way. So is a "–" for single players only: the mod has no value for them.

## A column is missing

The list is too wide for your screen, so columns are left out from the right. Or neither your game nor this server has the column's stat, for example because it belongs to a mod of another server, or to one that was removed. While you are on a server with Scoreline, the column's button in the [settings](features/choosing-columns.md#the-stat-columns) then has yellow text, and your game's log has a warning with the stat's ID. In the main menu and on a server without Scoreline there is neither, since a server you join later may have the stat.

!!! success "Fix"

    Put the stats that matter most into the first columns, or choose the shorter digital or decimal [time format](players/configuration.md#timeFormat) or a smaller GUI scale. For a stat this server does not have, [choose another one](features/choosing-columns.md), or keep the column for the servers that have it.

## The stat columns' buttons are greyed out

You opened the settings screen from the main menu. The game knows its items only once you are in a world, and the stat picker needs them.

!!! success "Fix"

    Join a world or a server, then open the settings screen from the pause menu.

## The mouse wheel does not change the hotbar slot

While the TAB list is shown, the wheel [scrolls the list](features/tab-list.md#many-players-and-small-screens), also when all players fit.

!!! success "Fix"

    Release TAB, or use the number keys.

## The stats change only every now and then

The server sets how often your game asks for fresh stats while you hold TAB: once a second by default. Between two answers the list shows the last values.

Nothing is wrong, so there is nothing to fix. A server admin can shorten the [refresh interval](admins/configuration.md#refreshIntervalMillis).

## The settings screen has no Server tab

The Server tab shows the settings of the server your game runs itself, so it appears only in singleplayer and while you host a LAN world.

!!! success "Fix"

    On someone else's server, its admin changes the [server configuration](admins/configuration.md).

## A change in the config file is lost or ignored

Scoreline reads its files only when it starts, and saving in the settings screen writes the whole file. An edit made while the game ran is therefore ignored until the next start, or overwritten by the settings screen. A value Scoreline cannot use is replaced by an allowed one, in the file too, with a warning in the log.

!!! success "Fix"

    Close the game or stop the server, edit the file, start again, and check the log for a warning from Scoreline. The [config files](config-files.md) page has the rules.

## Another mod's changes to the player list are gone

Scoreline draws its own player list in place of Minecraft's, so what other mods change in Minecraft's list, such as ping numbers or styling, does not appear in it.

There is no fix yet; see [The TAB list](features/tab-list.md#other-mods).

## A stat has a name such as `stat.examplemod.balance`

The stat comes from a mod on the server that has no text for its name, neither in your language nor in English. The list then shows the text's key. The same happens with `stat_type.…` in place of a type.

!!! success "Fix"

    Report it to the mod's author. The server's log has a warning that names the key and the file it is missing from.
