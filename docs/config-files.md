# Config files

Scoreline keeps its settings in two files in the `config` folder:

| File | Where | Its settings |
| --- | --- | --- |
| `scoreline-client.json` | Your game folder | [Client configuration](players/configuration.md) |
| `scoreline-server.json` | The server folder; in singleplayer and on a LAN host, the game folder | [Server configuration](admins/configuration.md) |

Both files follow the rules below.

## Where a value comes from

For each setting, Scoreline takes the first of these that has it:

1. The file in `config/`.
2. A file of the same name in the `defaultconfigs/` folder, for example from a modpack. Scoreline only reads it, never writes it.
3. Scoreline's default, given on the configuration pages.

This goes setting by setting. A setting that a modpack update adds to `defaultconfigs/` therefore also reaches players whose own file already exists but lacks that setting.

At every start, Scoreline writes the file in `config/` when it is missing, lacks a setting or holds a value that had to be corrected, so the file always shows every setting with the value in use. A file that already does stays as it is.

A value from `defaultconfigs/` is therefore written to the player's own file at the next start. If the modpack changes that default later, players who already have the setting in their file keep the old value.

## Changing a file by hand

Scoreline reads its files when it starts: the client file when the game starts, the server file when the server or world starts. Close the game or stop the server before you edit, then start it again.

Saving a change in the settings screen writes the whole file. Edits made by hand while the game was running are lost then.

## When something is wrong

| Situation | What Scoreline does | What you do |
| --- | --- | --- |
| A value is outside the allowed values | Uses the nearest allowed value, writes it to the file and logs a warning | Choose an allowed value if you want another one |
| A value cannot be read, such as text where a number belongs | Uses the default, writes it to the file and logs a warning | Set the value again |
| A stat is listed twice in [`statColumns`](players/configuration.md#statColumns) | Keeps it in the first column, empties the later one and logs a warning | Choose another stat for the empty column |
| The file is not valid JSON | Uses the defaults for every setting, logs why, and never overwrites the file; the settings screen cannot save either | Fix the file with the hint from the log, then restart |
| A key Scoreline does not know | Keeps it in the file and ignores it | Nothing; it may belong to a newer Scoreline |
