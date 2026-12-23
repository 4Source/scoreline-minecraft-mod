# When to use the API

Scoreline shows every statistic in Minecraft's own system, also those other mods add there. The API is for what that system cannot do.

| Your mod | Use |
| --- | --- |
| Is on the server and the clients, and counts something | Minecraft's statistics |
| Is only on the server | The API. NeoForge refuses clients that lack a statistic the server has registered |
| Keeps the value itself, such as a money balance | The API |

Minecraft's statistics have advantages where they fit: Minecraft saves the values, its statistics screen shows them, and they work without Scoreline.

## Minecraft's statistics

A general statistic is an entry in the registry `CUSTOM_STAT`. Register it, and add to it whenever it happens:

```java
package com.example.mymod;

import java.util.function.Supplier;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MyStatistics {
    private static final DeferredRegister<Identifier> STATISTICS = DeferredRegister.create(BuiltInRegistries.CUSTOM_STAT, "mymod");

    public static final Supplier<Identifier> QUESTS_COMPLETED = STATISTICS.register("quests_completed", id -> id);

    // Call this from your mod's constructor, with the event bus NeoForge passes to it
    public static void register(IEventBus modBus) {
        STATISTICS.register(modBus);
    }

    public static void onQuestCompleted(ServerPlayer player) {
        player.awardStat(QUESTS_COMPLETED.get());
    }
}
```

Its name comes from the key `stat.mymod.quests_completed` in the language file. Scoreline needs nothing else: the statistic is on the stat picker's General tab, with your mod's name.

A mod may also add a statistic type of its own, such as "Times Enchanted". If it counts items, blocks or mobs, the stat picker lists it below each of them. A type that counts something else has no place in the picker; its statistics work as a column when a player writes their [ID](../players/configuration.md#stat-ids) into the config file.

## The API

[Getting started](getting-started.md) adds a first stat, and [defining stats](defining-stats.md) shows everything a stat can have.
