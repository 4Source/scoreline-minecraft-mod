# Install

Scoreline is a NeoForge mod. Put the jar from the [download page](../download.md) into the `mods` folder, the same way as any other mod.

## Where to install it

| Installed on | What players see |
| --- | --- |
| Server and game | The TAB list with stat columns |
| Server only | Players without Scoreline see the normal list; players with it see the columns |
| Game only | Scoreline's list, but without stat columns, since the server sends no stats |

Players without Scoreline can still join a server that has it, and players with Scoreline can join servers without it.

### For server admins

Install the jar in the server's `mods` folder and restart the server. There is nothing to set up: the server answers the stat requests of players who have Scoreline, by default about once a second per player. The refresh interval and how many requests a player may send in a row are set in `config/scoreline-server.json`, which the server writes at its first start.

## Update check

At every start, NeoForge asks the Scoreline website whether a newer version exists, and shows it in the mod list. The request goes to `https://4source.github.io/scoreline-minecraft-mod/update.json` and carries nothing but the versions of Java, NeoForge, FancyModLoader and Scoreline.

To switch it off, set `versionCheck = false` in `config/fml.toml` in the game or server folder. This is NeoForge's own setting, so it switches the update check off for every mod, not only for Scoreline.
