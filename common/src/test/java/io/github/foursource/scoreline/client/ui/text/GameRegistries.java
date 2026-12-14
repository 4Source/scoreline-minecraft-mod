package io.github.foursource.scoreline.client.ui.text;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.function.Supplier;

import io.github.foursource.scoreline.RegistryTags;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.stats.StatType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Brings the game's registries to the state they have while a player is in a world, with another mod's stat types, its block {@code testmod:gem_ore}, its item {@code testmod:gem} and its general stat
 * {@code testmod:gems_polished} in them. A mod's mob is missing: what can be killed is a fixed list in vanilla, which only the loader extends.
 */
public final class GameRegistries {
    /** The namespace of the other mod. */
    private static final String MOD = "testmod";

    /** Not used: the class has only a static method. */
    private GameRegistries() {}

    /**
     * Fills vanilla's registries and gives every item its components. The bootstrap alone leaves the components out, because the game binds them only when it loads a world or joins a server; until
     * then asking an item whether it can take damage throws. Takes several seconds on the first call in a JVM.
     * <p>
     * Every test sees the mod's entries, whichever runs first, as a registry cannot give up an entry again.
     */
    public static void load() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.STAT_TYPE.containsKey(Identifier.fromNamespaceAndPath(MOD, "placed"))) {
            registerModEntries();
        }
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(DataComponentInitializers.PendingComponents::apply);
    }

    /**
     * Registers the mod's block, item and general stat, and a stat type over each registry the stat lists read and one over a registry they do not.
     */
    private static void registerModEntries() {
        try {
            register(BuiltInRegistries.BLOCK, "gem_ore", () -> new Block(BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, idOf("gem_ore")))));
            register(BuiltInRegistries.ITEM, "gem", () -> new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, idOf("gem")))));
            register(BuiltInRegistries.CUSTOM_STAT, "gems_polished", () -> idOf("gems_polished"));
            registerStatType("placed", BuiltInRegistries.BLOCK);
            registerStatType("enchanted", BuiltInRegistries.ITEM);
            registerStatType("tamed", BuiltInRegistries.ENTITY_TYPE);
            registerStatType("drunk", BuiltInRegistries.POTION);
            // A dot in the path: its stats begin like those of a definition testmod.jobs:done
            registerStatType("jobs.done", BuiltInRegistries.POTION);
        }
        catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Minecraft's registries changed inside", e);
        }
    }

    /**
     * Registers a stat type of the other mod.
     *
     * @param <T> what it counts
     * @param name its path
     * @param registry the registry of what it counts
     * @throws ReflectiveOperationException when the entry cannot be given its value
     */
    private static <T> void registerStatType(String name, Registry<T> registry) throws ReflectiveOperationException {
        register(BuiltInRegistries.STAT_TYPE, name, () -> new StatType<>(registry, Component.translatable("stat_type." + MOD + "." + name)));
    }

    /**
     * Registers an entry of the other mod. Mods register before the game closes its registries, at a moment a unit test cannot reach, so this opens the closed registry again and closes it after. The
     * registry's own {@code freeze} works only once, so what that does for a new entry is done here too.
     *
     * @param <T> what the registry holds
     * @param registry the registry
     * @param name the entry's path
     * @param entry makes the entry; called while the registry is open, because a block or an item announces itself to its registry when it is made
     * @throws ReflectiveOperationException when Minecraft's registries changed inside
     */
    private static <T> void register(Registry<T> registry, String name, Supplier<T> entry) throws ReflectiveOperationException {
        Field frozen = MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        Field announced = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        announced.setAccessible(true);
        Method bindValue = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
        bindValue.setAccessible(true);

        frozen.setBoolean(registry, false);
        // Only these two registries expect their entries to announce themselves
        boolean isAnnouncing = registry == BuiltInRegistries.BLOCK || registry == BuiltInRegistries.ITEM;
        announced.set(registry, isAnnouncing ? new IdentityHashMap<>() : null);
        T value = entry.get();
        Holder.Reference<T> holder = Registry.registerForHolder(registry, idOf(name), value);
        bindValue.invoke(holder, value);
        announced.set(registry, null);
        frozen.setBoolean(registry, true);
        // Loads the same tags again: until then, asking the new entry for its tags throws
        RegistryTags.of(registry).close();
    }

    /**
     * Makes an ID of the other mod.
     *
     * @param path its path
     * @return the ID
     */
    private static Identifier idOf(String path) {
        return Identifier.fromNamespaceAndPath(MOD, path);
    }
}
