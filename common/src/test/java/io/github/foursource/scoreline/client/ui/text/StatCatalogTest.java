package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.stats.StatFormatter;

public class StatCatalogTest {
    private static final String JUMPS = "minecraft.custom:minecraft.jump";
    private static final String DIAMOND_ORE_MINED = "minecraft.mined:minecraft.diamond_ore";
    private static final String DIAMOND_PICKAXE_USED = "minecraft.used:minecraft.diamond_pickaxe";
    private static final String ZOMBIES_KILLED = "minecraft.killed:minecraft.zombie";
    private static final String KILLED_BY_ZOMBIES = "minecraft.killed_by:minecraft.zombie";
    private static final String FIRE_MINED = "minecraft.mined:minecraft.fire";
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";
    private static final String WALK_ONE_CM = "minecraft.custom:minecraft.walk_one_cm";
    /** A stat of a block no mod registered: the stat type exists, the block does not. */
    private static final String UNKNOWN = "minecraft.mined:somemod.ore";
    /** A scoreboard criterion that is not a stat. */
    private static final String HEALTH = "health";
    /** Vanilla finds the jumps under this short form too, but the server accepts only the stat's own name. */
    private static final String JUMPS_ALIAS = "custom:minecraft.jump";

    /** Every warning the catalog gave, in order. */
    private final List<String> warnings = new ArrayList<>();
    /** A catalog that keeps its warnings in {@link #warnings}. */
    private final StatCatalog catalog = new StatCatalog(warnings::add);

    /** Fills vanilla's registries, which the stats and their objects live in; takes several seconds, once per JVM. */
    @BeforeAll
    static void loadRegistries() {
        GameRegistries.load();
    }

    /**
     * Lists the IDs of the stats that count one object, in the order of the list.
     *
     * @param stats the stats to search
     * @param objectPath the object's ID without its namespace, for example {@code diamond_ore}
     * @return the stat IDs
     */
    private static List<String> statIdsOf(List<StatColumn> stats, String objectPath) {
        return stats.stream().map(StatColumn::statId).filter(statId -> statId.endsWith(":minecraft." + objectPath)).toList();
    }

    /**
     * Tells whether a stat counts a block.
     *
     * @param statId the stat's ID
     * @return whether its type is one over the blocks
     */
    private static boolean isBlockStat(String statId) {
        return statId.startsWith("minecraft.mined:") || statId.startsWith("testmod.placed:");
    }

    /**
     * Bug: a general stat shown as "Jump: Custom"; the cache not kept, so every frame reads the registries again
     */
    @Test
    void t486_generalStatHasOnlyAName() {
        Optional<StatColumn> column = catalog.lookUp(JUMPS);

        assertAll(() -> assertEquals(Optional.of(new StatColumn(JUMPS, "stat.minecraft.jump", null, null, StatValueKind.COUNT)), column, "column"),
                () -> assertSame(column.orElseThrow(), catalog.lookUp(JUMPS).orElseThrow(), "the second lookup from the cache"), () -> assertEquals(List.of(), warnings, "warnings"));
    }

    /**
     * Bug: the type or the block's item missing; an item stat without its own icon
     */
    @Test
    void t487_blockAndItemStatsHaveNameTypeAndIcon() {
        assertAll(
                () -> assertEquals(Optional.of(new StatColumn(DIAMOND_ORE_MINED, "block.minecraft.diamond_ore", "stat_type.minecraft.mined", "minecraft:diamond_ore", StatValueKind.COUNT)),
                        catalog.lookUp(DIAMOND_ORE_MINED), "block"),
                () -> assertEquals(Optional.of(new StatColumn(DIAMOND_PICKAXE_USED, "item.minecraft.diamond_pickaxe", "stat_type.minecraft.used", "minecraft:diamond_pickaxe", StatValueKind.COUNT)),
                        catalog.lookUp(DIAMOND_PICKAXE_USED), "item"));
    }

    /**
     * Bug: vanilla's sentence key with {@code %s} shown as a header; a spawn egg used as icon against the spec
     */
    @Test
    void t488_mobStatsHaveScorelinesTypeKeysAndNoIcon() {
        assertAll(
                () -> assertEquals(Optional.of(new StatColumn(ZOMBIES_KILLED, "entity.minecraft.zombie", "scoreline.stat_type.killed", null, StatValueKind.COUNT)), catalog.lookUp(ZOMBIES_KILLED),
                        "killed"),
                () -> assertEquals(Optional.of(new StatColumn(KILLED_BY_ZOMBIES, "entity.minecraft.zombie", "scoreline.stat_type.killed_by", null, StatValueKind.COUNT)),
                        catalog.lookUp(KILLED_BY_ZOMBIES), "killed by"));
    }

    /**
     * Bug: an air icon drawn as an empty gap
     */
    @Test
    void t489_blockWithoutItemHasNoIcon() {
        assertEquals(Optional.of(new StatColumn(FIRE_MINED, "block.minecraft.fire", "stat_type.minecraft.mined", null, StatValueKind.COUNT)), catalog.lookUp(FIRE_MINED));
    }

    /**
     * Bug: a distance written in centimetres; a modded formatter crashing
     */
    @Test
    void t490_valueKindFromTheFormatter() {
        StatFormatter modded = value -> "modded " + value;

        assertAll(() -> assertEquals(StatValueKind.TIME, catalog.lookUp(PLAY_TIME).orElseThrow().kind(), "play time"),
                () -> assertEquals(StatValueKind.DISTANCE, catalog.lookUp(WALK_ONE_CM).orElseThrow().kind(), "walk one cm"),
                () -> assertEquals(StatValueKind.TIME, StatCatalog.kindOf(StatFormatter.TIME), "TIME"),
                () -> assertEquals(StatValueKind.DISTANCE, StatCatalog.kindOf(StatFormatter.DISTANCE), "DISTANCE"),
                () -> assertEquals(StatValueKind.TENTHS, StatCatalog.kindOf(StatFormatter.DIVIDE_BY_TEN), "DIVIDE_BY_TEN"),
                () -> assertEquals(StatValueKind.COUNT, StatCatalog.kindOf(StatFormatter.DEFAULT), "DEFAULT"),
                () -> assertEquals(StatValueKind.COUNT, StatCatalog.kindOf(modded), "a mod's own formatter"));
    }

    /**
     * Bug: an unknown stat crashing the frame, or a warning per frame; a column that stays "–" because the server refuses the alias
     */
    @Test
    void t491_unknownStatWarnsOnce() {
        Optional<StatColumn> first = catalog.lookUp(UNKNOWN);
        Optional<StatColumn> second = catalog.lookUp(UNKNOWN);
        // The other ways an ID names no column: a criterion that is not a stat, and a short form of a stat's name
        Optional<StatColumn> health = catalog.lookUp(HEALTH);
        catalog.lookUp(HEALTH);
        Optional<StatColumn> alias = catalog.lookUp(JUMPS_ALIAS);
        catalog.lookUp(JUMPS_ALIAS);

        assertAll(() -> assertEquals(Optional.empty(), first, "unknown, first"), () -> assertEquals(Optional.empty(), second, "unknown, second"),
                () -> assertEquals(Optional.empty(), health, "health"), () -> assertEquals(Optional.empty(), alias, "alias"), () -> assertEquals(3, warnings.size(), "one warning per ID: " + warnings),
                () -> assertTrue(warnings.getFirst().contains(UNKNOWN), "the first warning names the unknown ID: " + warnings.getFirst()),
                () -> assertTrue(warnings.get(1).contains(HEALTH), "the second warning names health: " + warnings.get(1)),
                () -> assertTrue(warnings.getLast().contains(JUMPS_ALIAS), "the third warning names the alias: " + warnings.getLast()));
    }

    /**
     * Bug: a stat that can never count, a missing one, another mod's type left out or listed twice, one without a tab listed, or a block and its item apart
     */
    @Test
    void t515_objectStatsListWhatCanCount() {
        List<StatColumn> stats = catalog.objectStats();
        List<String> statIds = stats.stream().map(StatColumn::statId).toList();
        long blockStatCount = statIds.stream().filter(StatCatalogTest::isBlockStat).count();
        int diamondOreCrafted = statIds.indexOf("minecraft.crafted:minecraft.diamond_ore");

        assertAll(
                () -> assertEquals(
                        List.of(DIAMOND_ORE_MINED, "testmod.placed:minecraft.diamond_ore", "minecraft.crafted:minecraft.diamond_ore", "minecraft.used:minecraft.diamond_ore",
                                "minecraft.picked_up:minecraft.diamond_ore", "minecraft.dropped:minecraft.diamond_ore", "testmod.enchanted:minecraft.diamond_ore"),
                        statIdsOf(stats, "diamond_ore"), "diamond ore: no broken"),
                () -> assertEquals(List.of("minecraft.broken:minecraft.diamond_pickaxe", "minecraft.crafted:minecraft.diamond_pickaxe", DIAMOND_PICKAXE_USED,
                        "minecraft.picked_up:minecraft.diamond_pickaxe", "minecraft.dropped:minecraft.diamond_pickaxe", "testmod.enchanted:minecraft.diamond_pickaxe"),
                        statIdsOf(stats, "diamond_pickaxe"), "diamond pickaxe: no mined"),
                () -> assertEquals(List.of(FIRE_MINED, "testmod.placed:minecraft.fire"), statIdsOf(stats, "fire"), "fire has no item"),
                () -> assertFalse(stats.get(statIds.indexOf(FIRE_MINED)).hasIcon(), "fire has no icon"),
                () -> assertTrue(statIds.stream().limit(blockStatCount).allMatch(StatCatalogTest::isBlockStat), "every block's stats come before the first item's"),
                () -> assertEquals(
                        List.of("minecraft.crafted:minecraft.diamond_ore", "minecraft.used:minecraft.diamond_ore", "minecraft.picked_up:minecraft.diamond_ore",
                                "minecraft.dropped:minecraft.diamond_ore", "testmod.enchanted:minecraft.diamond_ore"),
                        statIds.subList(diamondOreCrafted, diamondOreCrafted + 5), "an item's stats are together"),
                () -> assertEquals(List.of(), statIdsOf(stats, "air"), "air"), () -> assertEquals(List.of(), statIdsOf(stats, "cave_air"), "cave air"),
                () -> assertEquals(List.of(), statIdsOf(stats, "void_air"), "void air"),
                () -> assertTrue(statIds.stream().noneMatch(statId -> statId.startsWith("testmod.drunk:")), "a type that counts no item or block"));
    }

    /**
     * Bug: entities that cannot be killed offered, the armor stand missing, or another mod's type left out
     */
    @Test
    void t516_mobStatsListWhatCanBeKilled() {
        List<StatColumn> stats = catalog.mobStats();

        assertAll(() -> assertEquals(List.of(ZOMBIES_KILLED, KILLED_BY_ZOMBIES, "testmod.tamed:minecraft.zombie"), statIdsOf(stats, "zombie"), "zombie"),
                () -> assertEquals(List.of("minecraft.killed:minecraft.player", "minecraft.killed_by:minecraft.player", "testmod.tamed:minecraft.player"), statIdsOf(stats, "player"), "player"),
                () -> assertEquals(List.of("minecraft.killed:minecraft.armor_stand", "minecraft.killed_by:minecraft.armor_stand", "testmod.tamed:minecraft.armor_stand"),
                        statIdsOf(stats, "armor_stand"), "armor stand"),
                () -> assertEquals(List.of(), statIdsOf(stats, "arrow"), "arrow"), () -> assertEquals(List.of(), statIdsOf(stats, "item_frame"), "item frame"));
    }
}
