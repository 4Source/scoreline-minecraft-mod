# Getting started

This guide takes a NeoForge mod from nothing to its own stat in the TAB list. It uses the player's experience level, so you need no code of your own for the value. In the examples the mod's ID is `mymod` and its package `com.example.mymod`; put yours in their place.

Scoreline runs the stat on the server. Only the server needs your mod, and every player with Scoreline can then choose the stat as a column. A server without Scoreline ignores it, and your mod works there as before.

Not sure whether you need the API? If your mod is on the server and the clients and counts something, Minecraft's own statistics are enough: see [when to use the API](when-to-use-the-api.md).

## 1. Decide what to show

Every player can see every stat you add, for every online player. Do not add private values: read [who can see a stat](concepts.md#who-can-see-a-stat) first.

## 2. Add the dependency

The API is on Maven Central. In your `build.gradle`:

```groovy
repositories {
    mavenCentral()
}

dependencies {
    compileOnly 'io.github.4source:scoreline-api:0.6.0+26.3'
}
```

The version names Scoreline's version, then the Minecraft version your mod is for. [Maven Central](https://central.sonatype.com/artifact/io.github.4source/scoreline-api) lists the newest one.

Use `compileOnly`, and never pack the API into your mod's jar: Scoreline brings these classes itself.

## 3. Write the provider

A provider is one class that lists your mod's stats. Scoreline asks it each time a server starts.

`src/main/java/com/example/mymod/MyStats.java`:

```java
package com.example.mymod;

import java.util.List;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.api.StatProvider;

public final class MyStats implements StatProvider {
    @Override
    public List<StatDefinition> statDefinitions() {
        return List.of(
                StatDefinition.general("mymod", "level", StatKind.GAUGE, player -> player.experienceLevel).build());
    }
}
```

- `"mymod"` and `"level"` make the stat's ID, `mymod:level`. The first part must be your mod's ID, as it names your mod in the stat picker.
- `GAUGE` means that the value goes up and down; a value that only rises is a `COUNTER`.
- The last argument gives a player's value. It runs on the server thread for every request, so it must answer at once, without reading files or a database.

The class must be public and have a public constructor without parameters; without any constructor, as here, Java adds one.

Use the API's classes only in the provider and in classes that only the provider uses. On a server without Scoreline they do not exist, and any other code that uses them fails with a `NoClassDefFoundError`.

## 4. Register the provider

Scoreline finds the provider through a file whose name is the interface's full name. It holds your class's full name.

`src/main/resources/META-INF/services/io.github.foursource.scoreline.api.StatProvider`:

```text
com.example.mymod.MyStats
```

Your mod's main class needs no code for this, and `neoforge.mods.toml` no entry for Scoreline.

## 5. Name the stat

Scoreline builds the name's translation key from the ID: `stat.<mod ID>.<path>`. Put the text into your mod's language file.

`src/main/resources/assets/mymod/lang/en_us.json`:

```json
{
    "stat.mymod.level": "Level"
}
```

Other languages go into files beside it, such as `de_de.json`. The server sends each player the text in their language, or the English one, so the files are needed also for a mod that is only on the server.

## 6. See it in the TAB list

1. [Download](../download.md) Scoreline and put its jar into the `mods` folder of your development run's game folder: `run/mods` in a project made from NeoForge's template.
2. Start the game with `./gradlew runClient` and create a world with commands allowed. The game's log now has the line `1 API stat definitions from mymod`.
3. Open **Mods → Scoreline → Config** from the pause menu, click **Stat columns**, then a column's button. Your stat is on the **General** tab, with your mod's name at the right end of its row. Pick it and press **Save**.
4. Alone in a world, Minecraft shows no player list unless a scoreboard objective is in it. Add one with these two commands:

```text
/scoreboard objectives add test dummy
/scoreboard objectives setdisplay list test
```

Hold TAB: the list has a column *Level*. `/xp add @s 5 levels` changes its value.

If the stat is missing, search the log for a warning from Scoreline; [concepts](concepts.md#when-something-goes-wrong) lists them.

## Next steps

- [Defining stats](defining-stats.md): formats and units, stats about items, blocks and mobs, icons, players without a value.
- [Concepts](concepts.md): who sees a stat, what happens after an error, and what may change until v1.0.
- [API reference](api/index.md): every class and method.
- Tell players about your mod: post it in the discussion [Mods that use Scoreline's API](https://github.com/4Source/scoreline-minecraft-mod/discussions/34), and it joins the list on Scoreline's store page.
