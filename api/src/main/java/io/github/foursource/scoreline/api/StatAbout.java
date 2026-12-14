package io.github.foursource.scoreline.api;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * What a stat is about: one item, block or mob, those in a tag, or every one. A stat about several has a value for each of them, so "Times Sold" about every item is one column per item.
 * <p>
 * There are two ways to a list of the mod's own choice:
 * <ul>
 * <li><b>A tag of its own</b>, the better way for a fixed list. The mod ships {@code data/<mod ID>/tags/item/<name>.json} ({@code block} or {@code entity_type} in place of {@code item}) and passes
 * the tag to {@link #items}, {@link #blocks} or {@link #mobs}. A data pack can change the list.</li>
 * <li><b>One stat per object, all with the same ID</b>, for a list that is known only when the server starts, such as one from a config. Every object then counts as a definition, and all mods on a
 * server share 1,000 of them: Scoreline leaves out those past the limit, with a warning in the log. The list changes only when the server restarts.</li>
 * </ul>
 *
 * @param <T> what the stat's value function gets: {@link Item}, {@link Block} or {@link EntityType}
 */
public final class StatAbout<T> {
    /** Whether it is about items, blocks or mobs. */
    private final Sort sort;
    /** Whether it is about one, those in a tag, or every one. */
    private final Scope scope;
    /** The ID of the one object or of the tag, or null for every one. */
    private final @Nullable Identifier id;

    /**
     * Creates what a stat is about. Private, because {@code T} must fit the sort; the factory methods see to that.
     *
     * @param sort whether it is about items, blocks or mobs
     * @param scope whether it is about one, those in a tag, or every one
     * @param id the ID of the one object or of the tag, or null for every one
     */
    private StatAbout(Sort sort, Scope scope, @Nullable Identifier id) {
        this.sort = sort;
        this.scope = scope;
        this.id = id;
    }

    /**
     * Makes a stat about one item.
     *
     * @param item the item
     * @return what the stat is about
     * @throws IllegalArgumentException for air, which is also what the registry gives for an unknown item ID
     */
    public static StatAbout<Item> item(Item item) {
        if (item == Items.AIR) {
            throw new IllegalArgumentException("A stat cannot be about air, which is also what the registry gives for an unknown item ID");
        }
        return new StatAbout<>(Sort.ITEM, Scope.ONE, BuiltInRegistries.ITEM.getKey(item));
    }

    /**
     * Makes a stat about each item in a tag. Data packs can change the tag while the server runs; the stat follows it.
     *
     * @param tag the tag
     * @return what the stat is about
     */
    public static StatAbout<Item> items(TagKey<Item> tag) {
        return new StatAbout<>(Sort.ITEM, Scope.TAG, tag.location());
    }

    /**
     * Makes a stat about each item in the game, those of other mods included.
     *
     * @return what the stat is about
     */
    public static StatAbout<Item> everyItem() {
        return new StatAbout<>(Sort.ITEM, Scope.EVERY, null);
    }

    /**
     * Makes a stat about one block.
     *
     * @param block the block
     * @return what the stat is about
     * @throws IllegalArgumentException for air, cave air and void air; air is also what the registry gives for an unknown block ID
     */
    public static StatAbout<Block> block(Block block) {
        // Not a comparison with Blocks.AIR: cave air and void air are blocks of their own
        if (block.defaultBlockState().isAir()) {
            throw new IllegalArgumentException("A stat cannot be about " + block + "; air is also what the registry gives for an unknown block ID");
        }
        return new StatAbout<>(Sort.BLOCK, Scope.ONE, BuiltInRegistries.BLOCK.getKey(block));
    }

    /**
     * Makes a stat about each block in a tag. Data packs can change the tag while the server runs; the stat follows it.
     *
     * @param tag the tag
     * @return what the stat is about
     */
    public static StatAbout<Block> blocks(TagKey<Block> tag) {
        return new StatAbout<>(Sort.BLOCK, Scope.TAG, tag.location());
    }

    /**
     * Makes a stat about each block in the game, those of other mods included.
     *
     * @return what the stat is about
     */
    public static StatAbout<Block> everyBlock() {
        return new StatAbout<>(Sort.BLOCK, Scope.EVERY, null);
    }

    /**
     * Makes a stat about one kind of mob, or about players. Other entities, such as arrows and boats, are not refused here, but their stat is never shown.
     *
     * @param type the mob's type
     * @return what the stat is about
     */
    public static StatAbout<EntityType<?>> mob(EntityType<?> type) {
        return new StatAbout<>(Sort.MOB, Scope.ONE, BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    /**
     * Makes a stat about each kind of mob in a tag. Entities that are no mobs, such as arrows and boats, are left out. Data packs can change the tag while the server runs; the stat follows it.
     *
     * @param tag the tag
     * @return what the stat is about
     */
    public static StatAbout<EntityType<?>> mobs(TagKey<EntityType<?>> tag) {
        return new StatAbout<>(Sort.MOB, Scope.TAG, tag.location());
    }

    /**
     * Makes a stat about each kind of mob in the game and about players, those of other mods included.
     *
     * @return what the stat is about
     */
    public static StatAbout<EntityType<?>> everyMob() {
        return new StatAbout<>(Sort.MOB, Scope.EVERY, null);
    }

    /**
     * Tells whether the stat is about items, blocks or mobs.
     *
     * @return the sort
     */
    public Sort sort() {
        return sort;
    }

    /**
     * Tells whether the stat is about one object, those in a tag, or every one.
     *
     * @return the scope
     */
    public Scope scope() {
        return scope;
    }

    /**
     * Gives the name of the object or the tag.
     *
     * @return the object's ID for {@link Scope#ONE}, the tag's for {@link Scope#TAG}, null for {@link Scope#EVERY}
     */
    public @Nullable Identifier id() {
        return id;
    }

    /** The sorts of objects a stat can be about. */
    public enum Sort {
        /** Items. */
        ITEM,
        /** Blocks. */
        BLOCK,
        /** Mobs and players. */
        MOB,
    }

    /** How many objects a stat is about. */
    public enum Scope {
        /** One object. */
        ONE,
        /** Each object in a tag. */
        TAG,
        /** Each object in the game. */
        EVERY,
    }
}
