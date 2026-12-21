package io.github.foursource.scoreline.client.ui.statpicker;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.HeadingRow;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.Opening;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.StatRow;
import io.github.foursource.scoreline.client.ui.text.GameRegistries;
import io.github.foursource.scoreline.client.ui.text.StatCatalog;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import net.minecraft.locale.Language;

/**
 * The tabs, the items that open, the search and the column marks of the stat picker. All but the order of the full lists are tested over a few stats made here, so they need no registries.
 */
public class StatPickerStateTest {
    private static final StatColumn PLAY_TIME = generalStat("play_time");
    private static final StatColumn JUMP = generalStat("jump");
    private static final StatColumn DEATHS = generalStat("deaths");
    private static final StatColumn STONE_MINED = blockStat("mined", "stone");
    private static final StatColumn DIAMOND_ORE_MINED = blockStat("mined", "diamond_ore");
    private static final StatColumn DIAMOND_ORE_USED = blockStat("used", "diamond_ore");
    private static final StatColumn DEEPSLATE_DIAMOND_ORE_MINED = blockStat("mined", "deepslate_diamond_ore");
    private static final StatColumn ZOMBIES_KILLED = new StatColumn("minecraft.killed:minecraft.zombie", text("entity.minecraft.zombie"), text("scoreline.stat_type.killed"), null,
            ValueFormat.of(Form.NUMBER), "minecraft", "minecraft");

    /** The English texts the tests read. "Time Played" has no underscore, so only play time's ID matches "play_time". */
    private static final Map<String, String> ENGLISH = Map.ofEntries(Map.entry("stat.minecraft.play_time", "Time Played"), Map.entry("stat.minecraft.jump", "Jumps"),
            Map.entry("stat.minecraft.deaths", "Number of Deaths"), Map.entry("stat.minecraft.walk_one_cm", "Walk Distance"), Map.entry("stat.minecraft.animals_bred", "Animals Bred"),
            Map.entry("block.minecraft.stone", "Stone"), Map.entry("block.minecraft.diamond_ore", "Diamond Ore"), Map.entry("block.minecraft.deepslate_diamond_ore", "Deepslate Diamond Ore"),
            Map.entry("block.minecraft.magenta_stained_glass", "Magenta Stained Glass"), Map.entry("entity.minecraft.zombie", "Zombie"), Map.entry("stat_type.minecraft.mined", "Times Mined"),
            Map.entry("stat_type.minecraft.used", "Times Used"), Map.entry("stat_type.minecraft.crafted", "Times Crafted"), Map.entry("scoreline.stat_type.killed", "Killed"));

    /** Translates a text to English; a key without a translation becomes the fallback, else stays as it is, as Minecraft's language does. */
    private static final Function<StatText, String> TRANSLATE = text -> ENGLISH.getOrDefault(text.key(), text.fallback() != null ? text.fallback() : text.key());

    /** The six columns' values: columns 1, 2 and 4 show a stat, the others are empty. */
    private static final List<String> COLUMNS = List.of(PLAY_TIME.statId(), DEATHS.statId(), "", JUMP.statId(), "", "");

    /**
     * Makes a general stat.
     *
     * @param name the stat's path
     * @return the stat, without type and icon
     */
    private static StatColumn generalStat(String name) {
        return new StatColumn("minecraft.custom:minecraft." + name, text("stat.minecraft." + name), null, null, ValueFormat.of(Form.NUMBER), "minecraft", "minecraft");
    }

    /**
     * Makes the stat of a block or of the item it drops as.
     *
     * @param type the stat type's path, for example {@code mined}
     * @param block the block's path
     * @return the stat, with the block's item as its icon
     */
    private static StatColumn blockStat(String type, String block) {
        return objectStat(type, block, "block.minecraft." + block, "minecraft:" + block);
    }

    /**
     * Makes the stat of an object with a name or an icon of its own.
     *
     * @param type the stat type's path
     * @param object the object's path
     * @param nameKey the translation key of its name
     * @param iconItemId the ID of its icon's item, or null
     * @return the stat
     */
    private static StatColumn objectStat(String type, String object, String nameKey, String iconItemId) {
        return new StatColumn("minecraft." + type + ":minecraft." + object, text(nameKey), text("stat_type.minecraft." + type), iconItemId, ValueFormat.of(Form.NUMBER), "minecraft", "minecraft");
    }

    /**
     * Makes a text of Minecraft's, which has no fallback.
     *
     * @param key its translation key
     * @return the text
     */
    private static StatText text(String key) {
        return new StatText(key, null);
    }

    /**
     * Makes a general stat whose name is a made-up key, which every language leaves as it is.
     *
     * @param statId the stat's ID
     * @param name the key, which is also its text
     * @return the stat
     */
    private static StatColumn namedStat(String statId, String name) {
        return new StatColumn(statId, text(name), null, null, ValueFormat.of(Form.NUMBER), "z", "z");
    }

    /**
     * Makes the picker over the stats above, given in another order than it shows them.
     *
     * @param columnStatIds the columns' values
     * @param editedColumnIndex the edited column's index, or {@link StatPickerState#NO_COLUMN}
     * @return the picker's state, without a search
     */
    private static StatPickerState picker(List<String> columnStatIds, int editedColumnIndex) {
        return new StatPickerState(List.of(PLAY_TIME, JUMP, DEATHS), List.of(STONE_MINED, DIAMOND_ORE_MINED, DEEPSLATE_DIAMOND_ORE_MINED, DIAMOND_ORE_USED), List.of(ZOMBIES_KILLED), columnStatIds,
                editedColumnIndex, TRANSLATE);
    }

    /**
     * Makes a picker without columns over some stats.
     *
     * @param generalStats the General tab's stats
     * @param objectStats the Items tab's stats
     * @return the picker's state, without a search
     */
    private static StatPickerState pickerOver(List<StatColumn> generalStats, List<StatColumn> objectStats) {
        return new StatPickerState(generalStats, objectStats, List.of(), COLUMNS, StatPickerState.NO_COLUMN, TRANSLATE);
    }

    /**
     * Makes the heading of diamond ore as the Items tab should show it while no column shows one of its stats.
     *
     * @param opening which of its stats follow it
     * @return the heading
     */
    private static HeadingRow diamondOre(Opening opening) {
        return diamondOre(opening, List.of());
    }

    /**
     * Makes the heading of diamond ore as the Items tab should show it.
     *
     * @param opening which of its stats follow it
     * @param columnNumbers the other columns that show one of its stats
     * @return the heading
     */
    private static HeadingRow diamondOre(Opening opening, List<Integer> columnNumbers) {
        return new HeadingRow("minecraft.diamond_ore", text("block.minecraft.diamond_ore"), "minecraft:diamond_ore", opening, columnNumbers);
    }

    /**
     * Makes the row of a stat that no column shows.
     *
     * @param stat the stat, one of Minecraft's: under a heading its icon is the heading's
     * @param isUnderHeading whether it belongs to the heading above it
     * @return the row, which draws the stat's icon only as a row of its own
     */
    private static StatRow unmarked(StatColumn stat, boolean isUnderHeading) {
        return new StatRow(stat, isUnderHeading, 0, false, !isUnderHeading && stat.hasIcon());
    }

    /**
     * Finds the heading of an object.
     *
     * @param rows the rows to search
     * @param nameKey the translation key of the object's name
     * @return the first heading with that name
     */
    private static HeadingRow headingOf(List<PickerRow> rows, String nameKey) {
        return rows.stream().filter(HeadingRow.class::isInstance).map(HeadingRow.class::cast).filter(heading -> heading.name().key().equals(nameKey)).findFirst().orElseThrow();
    }

    /**
     * The names of rows that stand for an object of their own, so without the stats under a heading.
     *
     * @param rows the rows
     * @return each object's translated name, top down
     */
    private static List<String> objectNames(List<PickerRow> rows) {
        List<String> names = new ArrayList<>();
        for (PickerRow row : rows) {
            switch (row) {
            case HeadingRow heading -> names.add(TRANSLATE.apply(heading.name()));
            case StatRow statRow when !statRow.isUnderHeading() -> names.add(TRANSLATE.apply(statRow.stat().name()));
            case StatRow _ -> {
            }
            }
        }
        return names;
    }

    /**
     * Bug: a tab in registry order, the groups mixed, or a block and its item apart
     */
    @Test
    void t514_listsEachTabByName() {
        GameRegistries.load();
        StatCatalog catalog = new StatCatalog(warning -> {
        }, () -> {
        });
        StatPickerState full = new StatPickerState(catalog.generalStats(), catalog.objectStats(), catalog.mobStats(), COLUMNS, StatPickerState.NO_COLUMN, TRANSLATE);

        List<StatColumn> sortedGeneral = new ArrayList<>(catalog.generalStats());
        sortedGeneral.sort(Comparator.comparing(stat -> TRANSLATE.apply(stat.name()), String.CASE_INSENSITIVE_ORDER));
        List<PickerRow> general = full.rows(PickerTab.GENERAL);
        assertEquals(sortedGeneral.stream().map(stat -> unmarked(stat, false)).toList(), general);
        List<String> generalNames = objectNames(general);
        assertTrue(generalNames.contains("Jumps") && generalNames.indexOf("Jumps") < generalNames.indexOf("Walk Distance"), "\"Jumps\" before \"Walk Distance\"");

        for (PickerTab tab : List.of(PickerTab.ITEMS, PickerTab.MOBS)) {
            List<PickerRow> rows = full.rows(tab);
            List<String> names = objectNames(rows);
            assertEquals(rows.size(), names.size(), tab + " closed");
            assertEquals(names.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(), names, tab + " by name");
            assertEquals(rows.size(), rows.stream().distinct().count(), tab + " without repeats");
        }

        HeadingRow diamondOre = headingOf(full.rows(PickerTab.ITEMS), "block.minecraft.diamond_ore");
        full.toggle(diamondOre);
        List<PickerRow> items = full.rows(PickerTab.ITEMS);
        int heading = items.indexOf(diamondOre(Opening.ALL));
        assertEquals(
                List.of("minecraft.mined:minecraft.diamond_ore", "testmod.placed:minecraft.diamond_ore", "minecraft.crafted:minecraft.diamond_ore", "minecraft.used:minecraft.diamond_ore",
                        "minecraft.picked_up:minecraft.diamond_ore", "minecraft.dropped:minecraft.diamond_ore", "testmod.enchanted:minecraft.diamond_ore"),
                items.stream().filter(row -> row instanceof StatRow statRow && statRow.isUnderHeading()).map(row -> ((StatRow) row).stat().statId()).toList(), "a block and its item together");
        assertTrue(items.get(heading + 7) instanceof StatRow last && last.isUnderHeading(), "the stats follow their heading");
    }

    /**
     * Bug: the search not filtering, or ties not kept by name
     */
    @Test
    void t517_searchKeepsMatchesByName() {
        StatPickerState state = picker(COLUMNS, StatPickerState.NO_COLUMN);

        state.search("dmd ore");
        assertEquals(List.of(unmarked(DEEPSLATE_DIAMOND_ORE_MINED, false), diamondOre(Opening.CLOSED)), state.rows(PickerTab.ITEMS));

        state.search("zzz");
        for (PickerTab tab : PickerTab.values()) {
            assertEquals(List.of(), state.rows(tab), tab + " for \"zzz\"");
        }
    }

    /**
     * Bug: IDs not searched
     */
    @Test
    void t518_searchFindsAnId() {
        StatPickerState state = picker(COLUMNS, StatPickerState.NO_COLUMN);

        state.search("play_time");

        assertEquals(unmarked(PLAY_TIME, false), state.rows(PickerTab.GENERAL).getFirst());
    }

    /**
     * Bug: "Clear column" offered to the graph screen, or active for an empty column
     */
    @Test
    void t519_onlyAColumnWithAStatCanBeCleared() {
        StatPickerState withStat = picker(COLUMNS, 0);
        StatPickerState empty = picker(COLUMNS, 2);
        StatPickerState withoutColumn = picker(COLUMNS, StatPickerState.NO_COLUMN);

        assertAll(() -> assertTrue(withStat.hasColumn(), "column 1"), () -> assertTrue(withStat.canClear(), "column 1 shows a stat"), () -> assertTrue(empty.hasColumn(), "column 3"),
                () -> assertFalse(empty.canClear(), "column 3 is empty"), () -> assertFalse(withoutColumn.hasColumn(), "no column"), () -> assertFalse(withoutColumn.canClear(), "nothing to clear"));
    }

    /**
     * Bug: the edited column's stat shown as another's, or numbers off by one
     */
    @Test
    void t520_marksTheStatsOfTheColumns() {
        StatPickerState state = picker(COLUMNS, 0);

        assertEquals(List.of(new StatRow(JUMP, false, 4, false, false), new StatRow(DEATHS, false, 2, false, false), new StatRow(PLAY_TIME, false, 0, true, false)), state.rows(PickerTab.GENERAL));
        assertEquals(List.of(unmarked(DEEPSLATE_DIAMOND_ORE_MINED, false), diamondOre(Opening.CLOSED), unmarked(STONE_MINED, false)), state.rows(PickerTab.ITEMS));

        state.search("jumps");
        assertEquals(List.of(new StatRow(JUMP, false, 4, false, false)), state.rows(PickerTab.GENERAL), "in a search");
    }

    /**
     * Bug: the graph screen showing column marks
     */
    @Test
    void t522_noMarksWithoutAColumn() {
        assertEquals(List.of(unmarked(JUMP, false), unmarked(DEATHS, false), unmarked(PLAY_TIME, false)), picker(COLUMNS, StatPickerState.NO_COLUMN).rows(PickerTab.GENERAL));
    }

    /**
     * Bug: the ID weighing as much as the type, so every stat matches through "minecraft"; or the name weighing more, so letters scattered over a name beat the whole word in a type
     */
    @Test
    void t572_wholeWordInATypeBeatsScatteredLettersAndIds() {
        StatColumn glassCrafted = blockStat("crafted", "magenta_stained_glass");
        StatPickerState state = pickerOver(List.of(generalStat("animals_bred")), List.of(glassCrafted, STONE_MINED));

        state.search("mined");

        assertEquals(List.of(unmarked(STONE_MINED, false), unmarked(glassCrafted, false)), state.rows(PickerTab.ITEMS));
        assertEquals(List.of(), state.rows(PickerTab.GENERAL), "\"mined\" only in its ID");
    }

    /**
     * Bug: a search for a type that needs a second click, or an item opening for its name alone
     */
    @Test
    void t573_aTypeInTheSearchOpensTheItem() {
        StatPickerState state = pickerOver(List.of(), List.of(STONE_MINED, DIAMOND_ORE_MINED, DIAMOND_ORE_USED));
        assertEquals(List.of(diamondOre(Opening.CLOSED), unmarked(STONE_MINED, false)), state.rows(PickerTab.ITEMS), "without a search");

        state.search("diamond ore");
        assertEquals(List.of(diamondOre(Opening.CLOSED)), state.rows(PickerTab.ITEMS), "the name alone");

        state.search("diamond ore mined");
        assertEquals(List.of(diamondOre(Opening.BEST_MATCHES), unmarked(DIAMOND_ORE_MINED, true)), state.rows(PickerTab.ITEMS), "name and type");
    }

    /**
     * Bug: a heading that cannot be closed, hides its other stats for good, or stays open through the next search
     */
    @Test
    void t574_togglesAHeadingUntilTheNextSearch() {
        StatColumn stoneUsed = blockStat("used", "stone");
        StatPickerState state = pickerOver(List.of(), List.of(STONE_MINED, DIAMOND_ORE_MINED, DIAMOND_ORE_USED, stoneUsed));
        HeadingRow stone = new HeadingRow("minecraft.stone", text("block.minecraft.stone"), "minecraft:stone", Opening.CLOSED, List.of());
        List<PickerRow> closed = List.of(diamondOre(Opening.CLOSED), stone);

        state.toggle(diamondOre(Opening.CLOSED));
        assertEquals(List.of(diamondOre(Opening.ALL), unmarked(DIAMOND_ORE_MINED, true), unmarked(DIAMOND_ORE_USED, true), stone), state.rows(PickerTab.ITEMS), "opened");
        state.toggle(diamondOre(Opening.ALL));
        assertEquals(closed, state.rows(PickerTab.ITEMS), "closed again");

        state.search("diamond ore mined");
        state.toggle(diamondOre(Opening.BEST_MATCHES));
        assertEquals(List.of(diamondOre(Opening.ALL), unmarked(DIAMOND_ORE_MINED, true), unmarked(DIAMOND_ORE_USED, true)), state.rows(PickerTab.ITEMS), "all instead of the best");

        state.search("");
        assertEquals(closed, state.rows(PickerTab.ITEMS), "after the next search");
    }

    /**
     * Bug: the limit off by one, or taken per tab
     */
    @Test
    void t575_dropsMatchesBelowSeventyPercentOfTheBest() {
        // For "ab": 24 + 16 less 10 skipped letters; 16 + 16 less 11, which is exactly 70 % of it; one letter less
        StatColumn best = namedStat("z:1", "a" + "x".repeat(10) + "b");
        StatColumn atTheLimit = namedStat("z:2", "xa" + "x".repeat(11) + "b");
        StatColumn belowTheLimit = namedStat("z:3", "xa" + "x".repeat(12) + "b");
        StatPickerState state = pickerOver(List.of(best), List.of(belowTheLimit, atTheLimit));

        state.search("ab");

        assertEquals(List.of(unmarked(best, false)), state.rows(PickerTab.GENERAL));
        assertEquals(List.of(unmarked(atTheLimit, false)), state.rows(PickerTab.ITEMS));
    }

    /**
     * Bug: stats or rows counted instead of items, or a count without a search
     */
    @Test
    void t576_countsTheItemsFound() {
        StatPickerState state = picker(COLUMNS, 0);
        assertEquals(OptionalInt.empty(), state.hitCount(PickerTab.ITEMS), "no search");
        state.search("  ");
        assertEquals(OptionalInt.empty(), state.hitCount(PickerTab.ITEMS), "only spaces");

        state.search("diamond ore");
        state.toggle(diamondOre(Opening.CLOSED));

        assertEquals(OptionalInt.of(2), state.hitCount(PickerTab.ITEMS));
        assertEquals(OptionalInt.of(0), state.hitCount(PickerTab.GENERAL));
        assertEquals(OptionalInt.of(0), state.hitCount(PickerTab.MOBS));
    }

    /**
     * Bug: the picker opening away from the current stat, every item open, or a crash on the stat of a removed mod
     */
    @Test
    void t577_opensAtTheCurrentStat() {
        StatColumn stoneUsed = blockStat("used", "stone");
        StatPickerState state = new StatPickerState(List.of(PLAY_TIME), List.of(STONE_MINED, DIAMOND_ORE_MINED, DIAMOND_ORE_USED, stoneUsed), List.of(), List.of(DIAMOND_ORE_USED.statId()), 0,
                TRANSLATE);
        HeadingRow stone = new HeadingRow("minecraft.stone", text("block.minecraft.stone"), "minecraft:stone", Opening.CLOSED, List.of());

        assertEquals(PickerTab.ITEMS, state.initialTab());
        assertEquals(List.of(diamondOre(Opening.ALL), unmarked(DIAMOND_ORE_MINED, true), new StatRow(DIAMOND_ORE_USED, true, 0, true, false), stone), state.rows(PickerTab.ITEMS));
        state.search("diamond");
        assertEquals(List.of(diamondOre(Opening.CLOSED)), state.rows(PickerTab.ITEMS), "closed in a search");

        List<String> columns = List.of(ZOMBIES_KILLED.statId(), "", "minecraft.mined:somemod.ore");
        assertEquals(PickerTab.MOBS, picker(columns, 0).initialTab(), "a mob's stat");
        assertEquals(PickerTab.GENERAL, picker(columns, 1).initialTab(), "an empty column");
        assertEquals(PickerTab.GENERAL, picker(columns, 2).initialTab(), "an unknown stat");
        assertEquals(PickerTab.GENERAL, picker(columns, StatPickerState.NO_COLUMN).initialTab(), "no column");
    }

    /**
     * Bug: a closed item hiding that its stats are in use, its numbers out of order, or counting the edited column
     */
    @Test
    void t578_aHeadingShowsTheColumnsOfItsStats() {
        List<String> columns = List.of("", DIAMOND_ORE_USED.statId(), "", DIAMOND_ORE_MINED.statId(), "", "");

        assertEquals(diamondOre(Opening.CLOSED, List.of(2, 4)), headingOf(picker(columns, 0).rows(PickerTab.ITEMS), "block.minecraft.diamond_ore"));
        assertEquals(diamondOre(Opening.ALL, List.of(4)), headingOf(picker(columns, 1).rows(PickerTab.ITEMS), "block.minecraft.diamond_ore"), "column 2 edited");
    }

    /**
     * Bug: "Times Mined" twice under one torch, an item's stats under its crop's name, or no icon when only a later stat has one
     */
    @Test
    void t579_keepsObjectsWithOneNameOrOneIdApart() {
        // The torch block's item is the torch, so its mined stat has it as icon, as the catalog makes it
        StatColumn torchMined = objectStat("mined", "torch", "block.minecraft.torch", "minecraft:torch");
        StatColumn wallTorchMined = objectStat("mined", "wall_torch", "block.minecraft.torch", null);
        StatColumn torchUsed = objectStat("used", "torch", "block.minecraft.torch", "minecraft:torch");
        StatColumn cropsMined = objectStat("mined", "wheat", "block.minecraft.wheat", null);
        StatColumn wheatUsed = objectStat("used", "wheat", "item.minecraft.wheat", "minecraft:wheat");
        StatPickerState state = pickerOver(List.of(), List.of(torchMined, wallTorchMined, cropsMined, torchUsed, wheatUsed));

        HeadingRow torch = new HeadingRow("minecraft.torch", text("block.minecraft.torch"), "minecraft:torch", Opening.CLOSED, List.of());
        assertEquals(List.of(torch, unmarked(wallTorchMined, false), unmarked(cropsMined, false), unmarked(wheatUsed, false)), state.rows(PickerTab.ITEMS));
    }

    /**
     * Bug: a mistyped name key, so a tab's title shows the key itself, or two titles swapped
     */
    @Test
    void t582_tabsCarryVanillasNames() {
        GameRegistries.load();

        assertEquals(List.of("General", "Items", "Mobs"), Stream.of(PickerTab.values()).map(tab -> Language.getInstance().getOrDefault(tab.nameKey())).toList());
    }

    /**
     * Bug: a type with another's icon, a missing texture after a Minecraft update, or an item's icon replaced
     */
    @Test
    void t583_typesCarryVanillasSprites() {
        GameRegistries.load();
        StatCatalog catalog = new StatCatalog(warning -> {
        }, () -> {
        });
        Map<String, String> sprites = new TreeMap<>();
        for (StatColumn stat : catalog.objectStats()) {
            String sprite = unmarked(stat, true).typeSpriteId();
            if (stat.type().key().startsWith("stat_type.testmod.")) {
                assertNull(sprite, stat.statId() + " of another mod");
            }
            else {
                sprites.put(stat.type().key(), sprite);
            }
            assertNull(unmarked(stat, false).typeSpriteId(), stat.statId() + " alone");
        }

        assertEquals(Map.of("stat_type.minecraft.mined", "minecraft:statistics/block_mined", "stat_type.minecraft.broken", "minecraft:statistics/item_broken", "stat_type.minecraft.crafted",
                "minecraft:statistics/item_crafted", "stat_type.minecraft.used", "minecraft:statistics/item_used", "stat_type.minecraft.picked_up", "minecraft:statistics/item_picked_up",
                "stat_type.minecraft.dropped", "minecraft:statistics/item_dropped"), sprites);
        for (String sprite : sprites.values()) {
            String file = "/assets/minecraft/textures/gui/sprites/" + sprite.substring("minecraft:".length()) + ".png";
            assertNotNull(Language.class.getResource(file), file);
        }
        for (StatColumn stat : catalog.mobStats()) {
            assertNull(unmarked(stat, true).typeSpriteId(), stat.statId());
        }
    }

    /**
     * Bug: after a toggle, the keyboard's cursor lost because the heading opened, or on another object with the same name or ID
     */
    @Test
    void t585_aHeadingIsFoundAgainAfterAToggle() {
        HeadingRow torch = new HeadingRow("minecraft.torch", text("block.minecraft.torch"), null, Opening.CLOSED, List.of());

        assertTrue(torch.isSameObject(new HeadingRow("minecraft.torch", text("block.minecraft.torch"), null, Opening.ALL, List.of(2))), "opened");
        assertFalse(torch.isSameObject(new HeadingRow("minecraft.wall_torch", text("block.minecraft.torch"), null, Opening.CLOSED, List.of())), "another block with its name");
        assertFalse(torch.isSameObject(new HeadingRow("minecraft.torch", text("item.minecraft.torch"), null, Opening.CLOSED, List.of())), "another name with its ID");
    }

    /**
     * Bug: every mob in the picker headed by the bow of one mod's stat; a row's icon lost under a heading; an icon all of a mob's stats share left off its heading
     */
    @Test
    void t736_aHeadingShowsTheIconItsStatsShare() {
        StatColumn zombiesHunted = new StatColumn("examplemod.times_hunted:minecraft.zombie", text("entity.minecraft.zombie"), new StatText("stat_type.examplemod.times_hunted", "Times Hunted"),
                "minecraft:bow", ValueFormat.of(Form.NUMBER), "examplemod", "minecraft");
        // A mod's own mob, which Minecraft does not list, with two stats of the mod that both have the bow
        StatColumn ghostsHunted = new StatColumn("examplemod.times_hunted:examplemod.ghost", text("entity.examplemod.ghost"), new StatText("stat_type.examplemod.times_hunted", "Times Hunted"),
                "minecraft:bow", ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
        StatColumn ghostsTamed = new StatColumn("examplemod.times_tamed:examplemod.ghost", text("entity.examplemod.ghost"), new StatText("stat_type.examplemod.times_tamed", "Times Tamed"),
                "minecraft:bow", ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
        // Another of the mod's mobs, whose first stat has the bow and whose second has none
        StatColumn wispsHunted = new StatColumn("examplemod.times_hunted:examplemod.wisp", text("entity.examplemod.wisp"), new StatText("stat_type.examplemod.times_hunted", "Times Hunted"),
                "minecraft:bow", ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
        StatColumn wispsTamed = new StatColumn("examplemod.times_tamed:examplemod.wisp", text("entity.examplemod.wisp"), new StatText("stat_type.examplemod.times_tamed", "Times Tamed"), null,
                ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
        StatColumn questsCompleted = new StatColumn("examplemod:quests_completed", new StatText("stat.examplemod.quests_completed", "Quests Completed"), null, "minecraft:writable_book",
                ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
        StatPickerState state = new StatPickerState(List.of(questsCompleted), List.of(DIAMOND_ORE_MINED, DIAMOND_ORE_USED),
                List.of(ZOMBIES_KILLED, zombiesHunted, ghostsHunted, ghostsTamed, wispsHunted, wispsTamed), COLUMNS, StatPickerState.NO_COLUMN, TRANSLATE);
        state.toggle(headingOf(state.rows(PickerTab.MOBS), "entity.minecraft.zombie"));
        state.toggle(headingOf(state.rows(PickerTab.MOBS), "entity.examplemod.ghost"));
        state.toggle(headingOf(state.rows(PickerTab.MOBS), "entity.examplemod.wisp"));
        state.toggle(headingOf(state.rows(PickerTab.ITEMS), "block.minecraft.diamond_ore"));

        assertAll(
                () -> assertEquals(
                        List.of(new HeadingRow("examplemod.ghost", text("entity.examplemod.ghost"), "minecraft:bow", Opening.ALL, List.of()), new StatRow(ghostsHunted, true, 0, false, false),
                                new StatRow(ghostsTamed, true, 0, false, false), new HeadingRow("examplemod.wisp", text("entity.examplemod.wisp"), null, Opening.ALL, List.of()),
                                new StatRow(wispsHunted, true, 0, false, true), new StatRow(wispsTamed, true, 0, false, false),
                                new HeadingRow("minecraft.zombie", text("entity.minecraft.zombie"), null, Opening.ALL, List.of()), new StatRow(ZOMBIES_KILLED, true, 0, false, false),
                                new StatRow(zombiesHunted, true, 0, false, true)),
                        state.rows(PickerTab.MOBS), "mobs: the shared bow on the ghost's heading; none on the wisp's and the zombie's, whose stats differ, the bow on its own row"),
                () -> assertEquals(List.of(diamondOre(Opening.ALL), unmarked(DIAMOND_ORE_MINED, true), unmarked(DIAMOND_ORE_USED, true)), state.rows(PickerTab.ITEMS),
                        "items: the item on the heading only"),
                () -> assertEquals(List.of(new StatRow(questsCompleted, false, 0, false, true)), state.rows(PickerTab.GENERAL), "general: a row of its own with its icon"));
    }
}
