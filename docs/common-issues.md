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

## The Config button in the mod list is greyed out

**Cause:** the settings screen needs [YACL (Yet Another Config Lib)](https://docs.isxander.dev/yet-another-config-lib), which is not installed.

**Fix:** install YACL, or change the settings in [`config/scoreline-client.json`](config-files.md) while the game is closed.

## The settings screen has no Server tab

**Cause:** the Server tab shows the settings of the server your game runs itself, so it appears only in singleplayer and while you host a LAN world.

**Fix:** on someone else's server, its admin changes the [server configuration](admins/configuration.md).

## A change in the config file is lost or ignored

**Cause:** Scoreline reads its files only when it starts, and a change in the settings screen writes the whole file. An edit made while the game ran is therefore ignored until the next start, or overwritten by the settings screen. A value Scoreline cannot use is replaced by an allowed one, with a warning in the log.

**Fix:** close the game or stop the server, edit the file, start again, and check the log for a warning from Scoreline. The [config files](config-files.md) page has the rules.

## Another mod's changes to the player list are gone

**Cause:** Scoreline draws its own player list in place of Minecraft's, so what other mods change in Minecraft's list, such as ping numbers or styling, does not appear in it.

**Fix:** none yet; see [The TAB list](features/tab-list.md#other-mods).
