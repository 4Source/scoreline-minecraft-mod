package io.github.foursource.scoreline.client.ui.text;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.stats.StatType;

/**
 * Brings the game's registries to the state they have while a player is in a world, with another mod's stat types in them, for tests that list every stat.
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
     * Every test sees the mod's stat types, whichever runs first, as a registry cannot give up an entry again.
     */
    public static void load() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!BuiltInRegistries.STAT_TYPE.containsKey(Identifier.fromNamespaceAndPath(MOD, "placed"))) {
            registerModStatTypes();
        }
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(DataComponentInitializers.PendingComponents::apply);
    }

    /**
     * Registers a stat type over each registry the stat lists read and one over a registry they do not. Mods register before the game closes its registries, at a moment a unit test cannot reach, so
     * this opens the closed registry again. Its own {@code freeze} works only once, so what that does for a new entry is done here too.
     */
    private static void registerModStatTypes() {
        try {
            Field frozen = MappedRegistry.class.getDeclaredField("frozen");
            frozen.setAccessible(true);
            frozen.setBoolean(BuiltInRegistries.STAT_TYPE, false);
            register("placed", BuiltInRegistries.BLOCK);
            register("enchanted", BuiltInRegistries.ITEM);
            register("tamed", BuiltInRegistries.ENTITY_TYPE);
            register("drunk", BuiltInRegistries.POTION);
            frozen.setBoolean(BuiltInRegistries.STAT_TYPE, true);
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
    private static <T> void register(String name, Registry<T> registry) throws ReflectiveOperationException {
        StatType<T> type = new StatType<>(registry, Component.translatable("stat_type." + MOD + "." + name));
        Holder.Reference<StatType<?>> holder = Registry.registerForHolder(BuiltInRegistries.STAT_TYPE, Identifier.fromNamespaceAndPath(MOD, name), type);
        Method bindValue = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
        bindValue.setAccessible(true);
        bindValue.invoke(holder, type);
    }
}
