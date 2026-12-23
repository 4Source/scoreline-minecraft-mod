package io.github.foursource.scoreline.client.ui.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;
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
 * The one place on the client that turns a stat's ID into the {@link StatColumn} that names it, so no view has to know whether a stat comes from the game or from the server, and every view names it
 * the same way.
 * <p>
 * The game's stats stay the same until it closes; the server's change with each hello, with {@code /reload} and when the server is left.
 * <p>
 * Reads vanilla's registries, so it needs the game's bootstrap. One instance lives as long as the game client. Used on the client thread only.
 */
public class StatCatalog {
    /** Takes the warning about an unknown stat, for the log. */
    private final Consumer<String> warn;
    /** Every ID asked for since the server's stats last changed, with its answer; empty for an unknown one. Only chosen stats are asked for, so it stays small. */
    private final Map<String, Optional<StatColumn>> cache;
    /** Called after the server's stats changed, so a view can forget the columns it keeps. */
    private final Runnable onStatsChanged;
    /** Gives the display name of a mod installed here by its ID, or empty; asked for a mod the hello does not name. */
    private final Function<String, Optional<String>> installedModName;
    /** The IDs warned about as unknown; kept until the game closes, so each is warned about once, also after changing servers. */
    private final Set<String> unknownStatIds;
    /** The display names of the hello's mods by their IDs; empty before the first hello and after the server was left. */
    private final Map<String, String> mods;
    /** Every general stat, the game's then the server's; null until first asked for and after the server's stats changed. */
    private @Nullable List<StatColumn> generalStats;
    /** The game's general stats, in registry order; null until first asked for, then kept until the game closes. */
    private @Nullable List<StatColumn> minecraftsGeneralStats;
    /** Every item and block stat, the game's then the server's; null until first asked for and after the server's stats changed. */
    private @Nullable List<StatColumn> objectStats;
    /** The game's item and block stats: each block's mined stat, then each item's stats; null until first asked for, then kept until the game closes. */
    private @Nullable List<StatColumn> minecraftsObjectStats;
    /** Every mob stat, the game's then the server's; null until first asked for and after the server's stats changed. */
    private @Nullable List<StatColumn> mobStats;
    /** The game's mob stats, in registry order; null until first asked for, then kept until the game closes. */
    private @Nullable List<StatColumn> minecraftsMobStats;
    /** The descriptions of the last hello, from which new tags make the server's stats again; null before the first hello and after the server was left. */
    private @Nullable List<StatDescription> latestServerDescriptions;
    /** The stats of the server the player is on; null before the first hello and after the server was left. */
    private @Nullable ApiStats apiStats;

    /**
     * Creates the catalog without a server's stats; nothing is looked up yet.
     *
     * @param warn takes one message per unknown stat ID
     * @param onStatsChanged called after the server's stats changed, so a view can forget the columns it keeps
     * @param installedModName gives the display name of a mod installed here by its ID, or empty
     */
    public StatCatalog(Consumer<String> warn, Runnable onStatsChanged, Function<String, Optional<String>> installedModName) {
        this.warn = warn;
        this.cache = new HashMap<>();
        this.onStatsChanged = onStatsChanged;
        this.installedModName = installedModName;
        this.unknownStatIds = new HashSet<>();
        this.mods = new HashMap<>();
    }

    /**
     * Finds the column of a stat, from the game or from the server. An ID that names no stat is warned about once, but only while the stats of a server are known: without them, it may be a stat of
     * the server the player joins next.
     *
     * @param statId the stat's ID, already checked to be well formed
     * @return the stat's column, the same instance on every call until the server's stats change; empty when neither the game nor the server has such a stat
     */
    public Optional<StatColumn> lookUp(String statId) {
        Optional<StatColumn> cached = cache.get(statId);
        if (cached != null) {
            return cached;
        }

        Stat<?> stat = minecraftStat(statId);
        if (stat != null) {
            Optional<StatColumn> newColumn = Optional.of(columnOf(stat));
            cache.put(statId, newColumn);
            return newColumn;
        }
        else {
            if (apiStats != null) {
                Optional<StatColumn> apiColumn = apiStats.find(statId);
                if (apiColumn.isPresent()) {
                    cache.put(statId, apiColumn);
                    return apiColumn;
                }

                if (!unknownStatIds.contains(statId)) {
                    warn.accept("Unknown stat '" + statId + "' in the stat columns: its column is left out.");
                    unknownStatIds.add(statId);
                }
            }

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
     * Lists every general stat. The server's follow the game's.
     *
     * @return the game's stats in registry order, built on the first call, then the server's in its order; unmodifiable
     */
    public List<StatColumn> generalStats() {
        if (minecraftsGeneralStats == null) {
            List<StatColumn> columns = new ArrayList<>();
            for (Identifier id : BuiltInRegistries.CUSTOM_STAT) {
                columns.add(columnOf(Stats.CUSTOM.get(id)));
            }
            minecraftsGeneralStats = List.copyOf(columns);
        }

        if (generalStats == null) {
            generalStats = withServerStats(minecraftsGeneralStats, ApiStats::generalStats);
        }

        return generalStats;
    }

    /**
     * Lists every item and block stat a player can have: the mined stat of each block but air, then, for each item but air, broken where the item can break, crafted, used, picked up and dropped. The
     * stat types of other mods that count blocks or items follow vanilla's, for every block or item, as nobody knows which of them can count. The server's stats follow the game's.
     * <p>
     * Only call it while the player is in a world: the game knows which items can break only from then on, and throws before.
     *
     * @return the game's stats, blocks first, each part in registry order, an object's stats together, built on the first call, then the server's in its order; unmodifiable
     */
    public List<StatColumn> objectStats() {
        if (minecraftsObjectStats == null) {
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
            minecraftsObjectStats = List.copyOf(columns);
        }

        if (objectStats == null) {
            objectStats = withServerStats(minecraftsObjectStats, ApiStats::objectStats);
        }

        return objectStats;
    }

    /**
     * Lists the stats killed, killed by and those of other mods' stat types over entities, of every entity type that can be killed, which are those with attributes: the mobs, the player, the armor
     * stand and the mannequin. The server's stats follow the game's.
     *
     * @return the game's stats in registry order, in this order for each, built on the first call, then the server's in its order; unmodifiable
     */
    public List<StatColumn> mobStats() {
        if (minecraftsMobStats == null) {
            List<StatColumn> columns = new ArrayList<>();
            List<StatType<EntityType<?>>> otherTypes = otherTypesOver(BuiltInRegistries.ENTITY_TYPE, List.of(Stats.ENTITY_KILLED, Stats.ENTITY_KILLED_BY));
            for (EntityType<?> entityType : BuiltInRegistries.ENTITY_TYPE) {
                if (DefaultAttributes.hasSupplier(entityType)) {
                    columns.add(columnOf(Stats.ENTITY_KILLED.get(entityType)));
                    columns.add(columnOf(Stats.ENTITY_KILLED_BY.get(entityType)));
                    otherTypes.forEach(type -> columns.add(columnOf(type.get(entityType))));
                }
            }
            minecraftsMobStats = List.copyOf(columns);
        }

        if (mobStats == null) {
            mobStats = withServerStats(minecraftsMobStats, ApiStats::mobStats);
        }

        return mobStats;
    }

    /**
     * Names the mod a stat, item, block or mob comes from, for the label in the stat picker.
     *
     * @param modId the mod's ID
     * @return the mod's name, its ID if the name is unknown, or an empty text for Minecraft
     */
    public String modNameOf(String modId) {
        if (modId.equals("minecraft")) {
            return "";
        }
        String fromHello = mods.get(modId);
        return fromHello != null ? fromHello : installedModName.apply(modId).orElse(modId);
    }

    /**
     * Tells whether the stats of a server with Scoreline are known, so that an ID {@link #lookUp} does not find is certain to be left out of the TAB list.
     *
     * @return true from a hello until the server is left
     */
    public boolean hasServerStats() {
        return apiStats != null;
    }

    /**
     * Replaces the server's stats by those of a new hello: after a join, or after the player changed the language.
     *
     * @param hello the hello the server has sent
     */
    public void onHello(HelloPayload hello) {
        latestServerDescriptions = hello.descriptions();
        apiStats = new ApiStats(latestServerDescriptions);
        generalStats = null;
        objectStats = null;
        mobStats = null;
        cache.clear();
        mods.clear();
        for (ModName mod : hello.mods()) {
            mods.put(mod.modId(), mod.name());
        }
        onStatsChanged.run();
    }

    /** Drops the server's stats. Safe to call after leaving a server without any. */
    public void onServerLeft() {
        latestServerDescriptions = null;
        apiStats = null;
        generalStats = null;
        objectStats = null;
        mobStats = null;
        cache.clear();
        mods.clear();
        onStatsChanged.run();
    }

    /** Takes over which objects the tags hold now, after the server has sent them again. */
    public void onTagsUpdated() {
        if (latestServerDescriptions != null) {
            apiStats = new ApiStats(latestServerDescriptions);
        }
        generalStats = null;
        objectStats = null;
        mobStats = null;
        cache.clear();
        onStatsChanged.run();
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
     * @return its column, with the name and type as texts without a fallback, the icon, the format and the mod IDs of the stat and its object
     */
    private static <T> StatColumn columnOf(Stat<T> stat) {
        StatType<T> type = stat.getType();
        T value = stat.getValue();
        ValueFormat format = formatOf(stat.formatter);

        if (type == Stats.CUSTOM) {
            // A general stat counts no object: its value is its own identifier
            Identifier id = (Identifier) value;
            String modId = id.getNamespace();
            return new StatColumn(stat.getName(), new StatText("stat." + id.toLanguageKey(), null), null, null, format, modId, modId);
        }

        String modId = BuiltInRegistries.STAT_TYPE.getKey(type).getNamespace();
        if (!(value instanceof Block || value instanceof Item || value instanceof EntityType<?>)) {
            // A mod's stat type over its own registry, such as potions: about knows only items, blocks and mobs
            Identifier objectId = type.getRegistry().getKey(value);
            return new StatColumn(stat.getName(), new StatText(objectId.toLanguageKey(), null), new StatText(typeKeyOf(type), null), null, format, modId, objectId.getNamespace());
        }
        else {
            return StatColumn.about(stat.getName(), value, new StatText(typeKeyOf(type), null), null, format, modId);
        }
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

    /**
     * Finds Minecraft's stat with exactly this ID.
     *
     * @param statId the stat's full ID
     * @return the stat, or null if Minecraft has none by that ID
     */
    private static @Nullable Stat<?> minecraftStat(String statId) {
        // Criteria such as "health" are no stats. byName also resolves short forms ("custom:minecraft.jump"), which the server refuses
        Optional<ObjectiveCriteria> criterion = UniqueStatListSetting.isMinecraftStatId(statId) ? ObjectiveCriteria.byName(statId) : Optional.empty();
        return criterion.isPresent() && criterion.get() instanceof Stat<?> stat && stat.getName().equals(statId) ? stat : null;
    }

    /**
     * Joins the game's stats of one kind with the server's of the same kind, leaving out the server's that have the ID of one of Minecraft's, as {@link #lookUp} gives Minecraft's for those.
     *
     * @param minecrafts the game's stats of this kind
     * @param serverStats picks the server's list of this kind from its stats
     * @return the game's stats, then the server's in its order; unmodifiable
     */
    private List<StatColumn> withServerStats(List<StatColumn> minecrafts, Function<ApiStats, List<StatColumn>> serverStats) {
        List<StatColumn> columns = new ArrayList<>(minecrafts);
        if (apiStats != null) {
            for (StatColumn column : serverStats.apply(apiStats)) {
                if (minecraftStat(column.statId()) == null) {
                    columns.add(column);
                }
            }
        }
        return List.copyOf(columns);
    }
}
