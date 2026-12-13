# Server configuration

These settings live in `config/scoreline-server.json` in the server folder, which the server writes with the defaults at its first start; [config files](../config-files.md) says how Scoreline reads and writes it. The players' own settings are on the [client configuration](../players/configuration.md) page.

A dedicated server reads the file when it starts, so restart the server after editing it. In singleplayer and on the host of a LAN world, the settings screen's [Server tab](../players/configuration.md#hosting-a-world-the-server-tab) changes these settings while the world runs, as soon as you save.

## Refresh interval { #refreshIntervalMillis }

How often a player with Scoreline asks for fresh stats while holding TAB. The server tells each player the interval when they join, and their game asks that often.

- **Shorter** shows changes sooner, and costs the server more: one answer per player holding TAB and interval. 50 ms is one game tick; stats change at most that often, so a shorter interval would show nothing new.
- **Longer** saves work on a busy server; the TAB list then shows values that are up to one interval old.

The limits only rule out values that cannot work; whether your server handles an interval for its number of players is your call.

The server also enforces the interval, so a modified game cannot ask more often: each player may send one request per interval, plus the [request burst](#budgetCapacity). It allows requests slightly more often than the interval, 1 % (at least 1 ms), so network delay never makes a player's regular request too early. A request beyond that is not answered, and the player's TAB list keeps its last values until the next answer.

A change saved in the Server tab reaches every player with Scoreline at once. Players with a Scoreline older than v0.4 ask at most once a second.

<!-- generated refreshIntervalMillis -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Refresh interval | `refreshIntervalMillis` | 1000 ms | 50 ms to 60000 ms, in steps of 50 ms | v0.4 |

<!-- /generated -->

## Request burst { #budgetCapacity }

How many requests one player may send in a row before the refresh interval limits them.

A player's game asks once when TAB is pressed and then once per interval while it stays held. Pressing TAB again and again asks each time, and network delay can bring two requests in quick succession. The burst lets these extra requests through, so the TAB list shows fresh values on each press. Each unused request returns after one interval, so a player who keeps to the interval always has the whole burst.

- **Larger** forgives more presses in a short time, but lets a modified game get more answers at once. Over time the refresh interval still bounds how many it gets.
- **Smaller** answers fewer quick presses: a player who presses TAB again within the interval may see the values of the last answer for a moment.

<!-- generated budgetCapacity -->

| Name | Key | Default | Allowed values | Since |
| --- | --- | --- | --- | --- |
| Request burst | `budgetCapacity` | 5 | 1 to 20 | v0.4 |

<!-- /generated -->
