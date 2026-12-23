# Concepts

What Scoreline does with your mod's stats. How to create them is in [defining stats](defining-stats.md).

## Who can see a stat

!!! warning "Every player can see every API stat"

    Every player with Scoreline can choose every stat you add and see it for every online player. There is no way yet for you or the server's admin to limit that. Do not add values that players would want to keep private.

## When Scoreline calls your code

- **The provider** once each time a server starts, when the tags are loaded; in singleplayer that is each time a world is opened. The stats then stay the same until the next start.
- **A stat's function** on the server thread, while a player with the stat as a column looks at the TAB list: at every refresh, once for each online player.

On a server without Scoreline, or with one older than v0.6, nothing asks for your provider, and your mod works as if it were not there. That holds as long as only the provider [uses the API's classes](getting-started.md#3-write-the-provider).

## When something goes wrong

An error in one mod's stats never stops the server or another mod's stats. Scoreline writes a warning to the server's log:

| What happened | What Scoreline does | The warning |
| --- | --- | --- |
| The provider cannot be created | Leaves out all its stats | `A mod's stat provider could not be created, its stats are left out` |
| The provider throws, or returns `null` or a list with a `null` | Leaves out all its stats | `The stat provider com.example.mymod.MyStats failed, its stats are left out` |
| A value function throws | Switches that definition off until the server restarts; its columns show "–" | `Stat mymod:level of the mod mymod failed and is switched off until the server restarts` |
| The values of one stat take longer than 5 ms for all players together | Keeps the stat and warns once | `Provider of Stat mymod:level of the mod mymod took 7000000ns but expects to be faster than 5000000ns` |
| Two stats have the same ID | Keeps the first; Minecraft's come before any mod's | `The stat mymod:level of mymod is left out, its ID is already taken` |
| Two definitions with the same ID have some objects in common, such as a tag and an item in it | Keeps both; the first answers for the common ones | `The stat mymod:times_sold of mymod shares some of its items, blocks or mobs with an earlier definition, which answers for those` |
| There are more than 1,000 definitions | Leaves out the ones past the limit | `12 API stat definitions from mymod are left out, a server takes at most 1000` |
| A key has no English text | Shows players without a text in their language the key, or for a unit the number alone | `The stat mymod:level has no text for stat.mymod.level in assets/mymod/lang/en_us.json, so players without mymod see the key unless their own language has a text` |
| A unit's text cannot be used | Uses the English one, else the number alone | `The text for unit.mymod.coins in assets/mymod/lang/en_us.json cannot be used: …` |

The first three come with the error's stack trace. The two about texts appear only when a player with Scoreline joins, as Scoreline reads a language when a player first needs it.

## New versions of Scoreline

Until Scoreline v1.0, any version may change or remove classes and methods of the API. From v1.0 on it follows [semantic versioning](https://semver.org/): only a new major version may break your mod. The [changelog](../changelog.md) names the changes of each version.

Until then, for each new Scoreline version your mod should support:

1. Raise the API's version in your build and compile. A changed or removed method is a compile error.
2. Start a server with that Scoreline and your mod, and check the log for a warning from Scoreline.

If your built mod does not fit a newer API, only its stats are lost, with one of the warnings above. The server and the rest of your mod keep running.
