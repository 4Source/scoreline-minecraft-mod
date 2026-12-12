package io.github.foursource.scoreline.client.ui.text;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityType;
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
     * Finds what kind of value a stat holds from the formatter the game gave it. Vanilla's formatters are lambdas, so only their identity tells them apart.
     *
     * @param formatter the stat's formatter
     * @return the kind; {@link StatValueKind#COUNT} for every formatter that is not vanilla's, such as a mod's own
     */
    public static StatValueKind kindOf(StatFormatter formatter) {
        if (StatFormatter.TIME == formatter) {
            return StatValueKind.TIME;
        }
        else if (StatFormatter.DISTANCE == formatter) {
            return StatValueKind.DISTANCE;
        }
        else if (StatFormatter.DIVIDE_BY_TEN == formatter) {
            return StatValueKind.TENTHS;
        }
        else {
            return StatValueKind.COUNT;
        }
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
        StatValueKind kind = kindOf(stat.formatter);

        if (type == Stats.CUSTOM) {
            // A general stat counts no object: its value is its own identifier
            Identifier id = (Identifier) value;
            return new StatColumn(stat.getName(), "stat." + id.toLanguageKey(), null, null, kind);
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
        return new StatColumn(stat.getName(), nameKey, typeKeyOf(type), iconItemId, kind);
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
