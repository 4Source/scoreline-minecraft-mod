# Install

Scoreline is a NeoForge mod. Put the jar from the [download page](download.md) into the `mods` folder, the same way as any other mod.

## Where to install it

| Installed on | What players see |
| --- | --- |
| Server and client | The TAB list with stat columns |
| Server only | Players without Scoreline see the normal list; players with it see the columns |
| Client only | Scoreline's list, but without stat columns, since the server sends no stats |

Players without Scoreline can still join a server that has it, and players with Scoreline can join servers without it.

### For players

Put the jar into your game's `mods` folder; Scoreline needs no other mod. Its [settings screen](players/configuration.md#the-settings-screen) opens from the mod list, and there you [choose the columns](features/choosing-columns.md) of your TAB list.

### For server admins

Put the jar into the server's `mods` folder and restart the server. It works without any setup: the server answers the stat requests of players who have Scoreline. Each of them chooses their own columns, so they can see any statistic of every online player, including the stats that your server's mods add through [Scoreline's API](features/mod-stats.md). To tune it for your server, see the [server configuration](admins/configuration.md).

## Update check

At every start, NeoForge asks the Scoreline website whether a newer version exists, and shows it in the mod list. The request goes to `https://4source.github.io/scoreline-minecraft-mod/update.json` and carries nothing but the versions of Java, NeoForge, FancyModLoader and Scoreline.

To switch it off, set `versionCheck = false` in `config/fml.toml` in the client or server folder. This is NeoForge's own setting, so it switches the update check off for every mod, not only for Scoreline.
