package io.github.foursource.scoreline.client.ui.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * The one place on the client that knows the game's stats: it turns a stat's ID into the {@link StatColumn} that names it, so every view names a stat the same way.
 * <p>
 * Reads vanilla's registries, so it needs the game's bootstrap. One instance lives as long as the game client. Used on the client thread only.
 */
public class StatCatalog {
    /** Takes the warning about an unknown stat, for the log. */
    private final Consumer<String> warn;
    /** Every ID asked for so far; empty for an unknown one, so it is warned about only once. Only chosen stats are asked for, so it stays small. */
    private final Map<String, Optional<StatColumn>> cache;
    /** Every general stat, in registry order; null until first asked for. */
    private @Nullable List<StatColumn> generalStats;
    /** Every item and block stat: each block's mined stat, then each item's stats; null until first asked for. */
    private @Nullable List<StatColumn> objectStats;
    /** Every mob stat, in registry order; null until first asked for. */
    private @Nullable List<StatColumn> mobStats;

    /**
     * Creates the catalog; nothing is looked up yet.
     *
     * @param warn takes one message per unknown stat ID
     */
    public StatCatalog(Consumer<String> warn) {
        this.warn = warn;
        cache = new HashMap<>();
    }

    /**
     * Finds the column of a stat. An ID that names no stat, for example because its mod is missing, is warned about once.
     *
     * @param statId the stat's ID, already checked to be well formed
     * @return the stat's column, the same instance on every call; empty when the game has no such stat
     */
    public Optional<StatColumn> lookUp(String statId) {
        Optional<StatColumn> cached = cache.get(statId);
        if (cached != null) {
            return cached;
        }

        // Criteria such as "health" are no stats. byName also resolves short forms ("custom:minecraft.jump"), which the server refuses
        Optional<ObjectiveCriteria> criterion = ObjectiveCriteria.byName(statId);
        if (criterion.isPresent() && criterion.get() instanceof Stat<?> stat && stat.getName().equals(statId)) {
            Optional<StatColumn> newColumn = Optional.of(columnOf(stat));
            cache.put(statId, newColumn);
            return newColumn;
        }
        else {
            warn.accept("Unknown stat '" + statId + "' in the stat columns: its column is left out.");
            Optional<StatColumn> newColumn = Optional.empty();
            cache.put(statId, newColumn);
            return newColumn;
        }
    }

    /**
     * Finds how a stat's values are written from the formatter the game gave it. Vanilla's formatters are lambdas, so only their identity tells them apart.
     *
     * @param formatter the stat's formatter
     * @return the format; one decimal place for vanilla's tenths, such as damage; a whole number for every formatter that is not vanilla's, such as a mod's own
     */
    public static ValueFormat formatOf(StatFormatter formatter) {
        if (StatFormatter.TIME == formatter) {
            return ValueFormat.of(Form.TIME);
        }
        else if (StatFormatter.DISTANCE == formatter) {
            return ValueFormat.of(Form.DISTANCE);
        }
        else if (StatFormatter.DIVIDE_BY_TEN == formatter) {
            return new ValueFormat(Form.DECIMALS, 1, null);
        }
        else {
            return ValueFormat.of(Form.NUMBER);
        }
    }

    /**
     * Lists every general stat.
     *
     * @return the stats in registry order, built on the first call; unmodifiable
     */
    public List<StatColumn> generalStats() {
        if (generalStats == null) {
            List<StatColumn> columns = new ArrayList<>();
            for (Identifier id : BuiltInRegistries.CUSTOM_STAT) {
                columns.add(columnOf(Stats.CUSTOM.get(id)));
            }
            generalStats = List.copyOf(columns);
        }
        return generalStats;
    }

    /**
     * Lists every item and block stat a player can have: the mined stat of each block but air, then, for each item but air, broken where the item can break, crafted, used, picked up and dropped. The
     * stat types of other mods that count blocks or items follow vanilla's, for every block or item, as nobody knows which of them can count.
     * <p>
     * Only call it while the player is in a world: the game knows which items can break only from then on, and throws before.
     *
     * @return the stats, blocks first, each part in registry order, an object's stats together, built on the first call; unmodifiable
     */
    public List<StatColumn> objectStats() {
        if (objectStats == null) {
            List<StatColumn> columns = new ArrayList<>();
            List<StatType<Block>> otherBlockTypes = otherTypesOver(BuiltInRegistries.BLOCK, List.of(Stats.BLOCK_MINED));
            List<StatType<Item>> otherItemTypes = otherTypesOver(BuiltInRegistries.ITEM, List.of(Stats.ITEM_BROKEN, Stats.ITEM_CRAFTED, Stats.ITEM_USED, Stats.ITEM_PICKED_UP, Stats.ITEM_DROPPED));
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!block.defaultBlockState().isAir()) {
                    columns.add(columnOf(Stats.BLOCK_MINED.get(block)));
                    otherBlockTypes.forEach(type -> columns.add(columnOf(type.get(block))));
                }
            }
            for (Item item : BuiltInRegistries.ITEM) {
                if (item != Items.AIR) {
                    if (item.getDefaultInstance().isDamageableItem()) {
                        columns.add(columnOf(Stats.ITEM_BROKEN.get(item)));
                    }
                    columns.add(columnOf(Stats.ITEM_CRAFTED.get(item)));
                    columns.add(columnOf(Stats.ITEM_USED.get(item)));
                    columns.add(columnOf(Stats.ITEM_PICKED_UP.get(item)));
                    columns.add(columnOf(Stats.ITEM_DROPPED.get(item)));
                    otherItemTypes.forEach(type -> columns.add(columnOf(type.get(item))));
                }
            }
            objectStats = List.copyOf(columns);
        }
        return objectStats;
    }

    /**
     * Lists the stats killed, killed by and those of other mods' stat types over entities, of every entity type that can be killed, which are those with attributes: the mobs, the player, the armor
     * stand and the mannequin.
     *
     * @return the stats in registry order, in this order for each, built on the first call; unmodifiable
     */
    public List<StatColumn> mobStats() {
        if (mobStats == null) {
            List<StatColumn> columns = new ArrayList<>();
            List<StatType<EntityType<?>>> otherTypes = otherTypesOver(BuiltInRegistries.ENTITY_TYPE, List.of(Stats.ENTITY_KILLED, Stats.ENTITY_KILLED_BY));
            for (EntityType<?> entityType : BuiltInRegistries.ENTITY_TYPE) {
                if (DefaultAttributes.hasSupplier(entityType)) {
                    columns.add(columnOf(Stats.ENTITY_KILLED.get(entityType)));
                    columns.add(columnOf(Stats.ENTITY_KILLED_BY.get(entityType)));
                    otherTypes.forEach(type -> columns.add(columnOf(type.get(entityType))));
                }
            }
            mobStats = List.copyOf(columns);
        }
        return mobStats;
    }

    /**
     * Finds the stat types a list does not name itself: those of other mods.
     *
     * @param <T> what the types count, for example blocks
     * @param registry the registry of what they count
     * @param named the types the list names itself, to place or filter their stats
     * @return every other type that counts entries of the registry, in registry order
     */
    private static <T> List<StatType<T>> otherTypesOver(Registry<T> registry, List<StatType<T>> named) {
        List<StatType<T>> types = new ArrayList<>();
        for (StatType<?> type : BuiltInRegistries.STAT_TYPE) {
            if (type.getRegistry() == registry && !named.contains(type)) {
                // A type holds the registry of what it counts, so the same registry means the same T
                @SuppressWarnings("unchecked")
                StatType<T> sameType = (StatType<T>) type;
                types.add(sameType);
            }
        }
        return types;
    }

    /**
     * Builds the column of a stat the game knows.
     *
     * @param <T> what the stat counts, for example a block
     * @param stat the stat to show
     * @return its column, with the translation keys, the icon and the value kind
     */
    private static <T> StatColumn columnOf(Stat<T> stat) {
        StatType<T> type = stat.getType();
        T value = stat.getValue();
        ValueFormat format = formatOf(stat.formatter);

        if (type == Stats.CUSTOM) {
            // A general stat counts no object: its value is its own identifier
            Identifier id = (Identifier) value;
            return new StatColumn(stat.getName(), "stat." + id.toLanguageKey(), null, null, format);
        }

        String nameKey;
        Item icon = Items.AIR; // air stands for "no icon"
        if (value instanceof Block block) {
            nameKey = block.getDescriptionId();
            icon = block.asItem(); // air for a block without an item, such as fire
        }
        else if (value instanceof Item item) {
            nameKey = item.getDescriptionId();
            icon = item;
        }
        else if (value instanceof EntityType<?> entityType) {
            nameKey = entityType.getDescriptionId();
        }
        else {
            // A mod's stat type over its own registry
            nameKey = type.getRegistry().getKey(value).toLanguageKey();
        }

        String iconItemId = icon == Items.AIR ? null : BuiltInRegistries.ITEM.getKey(icon).toString();
        return new StatColumn(stat.getName(), nameKey, typeKeyOf(type), iconItemId, format);
    }

    /**
     * Finds the translation key of a stat type's name, for example "Times Mined".
     *
     * @param type the stat type, not the general one
     * @return Scoreline's own key for killed and killed by, because vanilla's are whole sentences with placeholders; otherwise vanilla's key
     */
    private static String typeKeyOf(StatType<?> type) {
        if (type == Stats.ENTITY_KILLED) {
            return "scoreline.stat_type.killed";
        }
        if (type == Stats.ENTITY_KILLED_BY) {
            return "scoreline.stat_type.killed_by";
        }
        return "stat_type." + BuiltInRegistries.STAT_TYPE.getKey(type).toLanguageKey();
    }
}
