package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.foursource.scoreline.RegistryTags;
import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import io.github.foursource.scoreline.server.ServerSettings;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.StatFormatter;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class StatCatalogTest {
    private static final String JUMPS = "minecraft.custom:minecraft.jump";
    private static final String DIAMOND_ORE_MINED = "minecraft.mined:minecraft.diamond_ore";
    private static final String DIAMOND_PICKAXE_USED = "minecraft.used:minecraft.diamond_pickaxe";
    private static final String ZOMBIES_KILLED = "minecraft.killed:minecraft.zombie";
    private static final String KILLED_BY_ZOMBIES = "minecraft.killed_by:minecraft.zombie";
    private static final String FIRE_MINED = "minecraft.mined:minecraft.fire";
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";
    private static final String DAMAGE_DEALT = "minecraft.custom:minecraft.damage_dealt";
    private static final String WALK_ONE_CM = "minecraft.custom:minecraft.walk_one_cm";
    /** A stat of a block no mod registered: the stat type exists, the block does not. */
    private static final String UNKNOWN = "minecraft.mined:somemod.ore";
    /** A scoreboard criterion that is not a stat. */
    private static final String HEALTH = "health";
    /** Vanilla finds the jumps under this short form too, but the server accepts only the stat's own name. */
    private static final String JUMPS_ALIAS = "custom:minecraft.jump";

    /** A general stat of the server's mod, with a type, an icon and a unit. */
    private static final String BALANCE = "examplemod:balance";
    /** The balance's name, with the text a client without the mod shows. */
    private static final StatText BALANCE_NAME = new StatText("stat.examplemod.balance", "Balance");
    /** The balance's type, with the text a client without the mod shows. */
    private static final StatText MONEY = new StatText("stat_type.examplemod.money", "Money");
    /** The balance's format: a whole number with a unit, "12 coins". */
    private static final ValueFormat COINS = new ValueFormat(Form.NUMBER, 0, new StatText("examplemod.unit.coins", "%s coins"));
    /** A general stat of the server's mod without a type. */
    private static final String QUESTS = "examplemod:quests_completed";
    /** A stat ID in the API's form that no server has. */
    private static final String GONE = "examplemod:gone";
    /** The type of the mod's stats about objects. */
    private static final StatText MINED_WITH = new StatText("stat_type.examplemod.mined_with", "Mined With");

    /** The display names of the mods installed here, as the loader gives them; Minecraft's included, as NeoForge lists it as a mod. */
    private static final Map<String, String> INSTALLED_MODS = Map.of("minecraft", "Minecraft", "examplemod", "Example Mod (installed)", "othermod", "Other Mod");

    /** Every warning the catalog gave, in order. */
    private final List<String> warnings = new ArrayList<>();
    /** How often the catalog said that the server's stats changed. */
    private int statsChanges;
    /** What a test does when the catalog says so, besides counting it. */
    private Runnable onStatsChanged = () -> {
    };
    /** A catalog that keeps its warnings in {@link #warnings} and counts its changes in {@link #statsChanges}. */
    private final StatCatalog catalog = new StatCatalog(warnings::add, () -> {
        statsChanges++;
        onStatsChanged.run();
    }, modId -> Optional.ofNullable(INSTALLED_MODS.get(modId)));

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
     * Makes a hello of the current version with some stats of other mods.
     *
     * @param descriptions the stats, in the server's order
     * @return the hello
     */
    private static HelloPayload hello(StatDescription... descriptions) {
        return helloWithMods(List.of(), descriptions);
    }

    /**
     * Makes a hello of the current version with the names of some mods and their stats.
     *
     * @param mods the mods' names, as the server's loader gives them
     * @param descriptions the stats, in the server's order
     * @return the hello
     */
    private static HelloPayload helloWithMods(List<ModName> mods, StatDescription... descriptions) {
        return new HelloPayload(Protocol.VERSION, ServerSettings.REFRESH_INTERVAL.defaultValue(), mods, List.of(descriptions));
    }

    /**
     * Makes the description of a general stat with a name alone.
     *
     * @param id the stat's ID
     * @return the description, counted as a whole number, without type and icon
     */
    private static StatDescription general(String id) {
        return new StatDescription(Identifier.parse(id), StatKind.COUNTER, new StatText("stat." + id.replace(':', '.'), id), null, ValueFormat.of(Form.NUMBER), null, null);
    }

    /**
     * Makes the description of a stat about items, blocks or mobs, with the type {@link #MINED_WITH}.
     *
     * @param id the description's ID, before the dot of its stats' IDs
     * @param about what it is about
     * @param iconItemId the ID of its icon's item, or null for none
     * @return the description, counted as a whole number
     */
    private static StatDescription about(String id, StatAbout<?> about, @Nullable String iconItemId) {
        return new StatDescription(Identifier.parse(id), StatKind.COUNTER, null, MINED_WITH, ValueFormat.of(Form.NUMBER), StatTarget.of(about),
                iconItemId == null ? null : Identifier.parse(iconItemId));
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
     * Lists the stat IDs of some columns.
     *
     * @param stats the columns
     * @return their IDs, in order
     */
    private static List<String> statIds(List<StatColumn> stats) {
        return stats.stream().map(StatColumn::statId).toList();
    }

    /**
     * Counts how often a stat is listed.
     *
     * @param stats the list
     * @param statId the stat's ID
     * @return the number of its columns in the list
     */
    private static long count(List<StatColumn> stats, String statId) {
        return stats.stream().filter(stat -> stat.statId().equals(statId)).count();
    }

    /**
     * Checks that each column of the game's part of a list is the same object as before.
     *
     * @param before the list before the server's stats changed
     * @param after the list after
     * @param message which list
     */
    private static void assertGamePartKept(List<StatColumn> before, List<StatColumn> after, String message) {
        assertTrue(after.size() >= before.size(), message + ": the game's part is there");
        for (int i = 0; i < before.size(); i++) {
            assertSame(before.get(i), after.get(i), message + ": column " + i);
        }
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

        assertAll(() -> assertEquals(Optional.of(new StatColumn(JUMPS, text("stat.minecraft.jump"), null, null, ValueFormat.of(Form.NUMBER), "minecraft", "minecraft")), column, "column"),
                () -> assertSame(column.orElseThrow(), catalog.lookUp(JUMPS).orElseThrow(), "the second lookup from the cache"), () -> assertEquals(List.of(), warnings, "warnings"));
    }

    /**
     * Bug: the type or the block's item missing; an item stat without its own icon
     */
    @Test
    void t487_blockAndItemStatsHaveNameTypeAndIcon() {
        assertAll(
                () -> assertEquals(Optional.of(new StatColumn(DIAMOND_ORE_MINED, text("block.minecraft.diamond_ore"), text("stat_type.minecraft.mined"), "minecraft:diamond_ore",
                        ValueFormat.of(Form.NUMBER), "minecraft", "minecraft")), catalog.lookUp(DIAMOND_ORE_MINED), "block"),
                () -> assertEquals(Optional.of(new StatColumn(DIAMOND_PICKAXE_USED, text("item.minecraft.diamond_pickaxe"), text("stat_type.minecraft.used"), "minecraft:diamond_pickaxe",
                        ValueFormat.of(Form.NUMBER), "minecraft", "minecraft")), catalog.lookUp(DIAMOND_PICKAXE_USED), "item"));
    }

    /**
     * Bug: vanilla's sentence key with {@code %s} shown as a header; a spawn egg used as icon against the spec
     */
    @Test
    void t488_mobStatsHaveScorelinesTypeKeysAndNoIcon() {
        assertAll(
                () -> assertEquals(
                        Optional.of(new StatColumn(ZOMBIES_KILLED, text("entity.minecraft.zombie"), text("scoreline.stat_type.killed"), null, ValueFormat.of(Form.NUMBER), "minecraft", "minecraft")),
                        catalog.lookUp(ZOMBIES_KILLED), "killed"),
                () -> assertEquals(
                        Optional.of(
                                new StatColumn(KILLED_BY_ZOMBIES, text("entity.minecraft.zombie"), text("scoreline.stat_type.killed_by"), null, ValueFormat.of(Form.NUMBER), "minecraft", "minecraft")),
                        catalog.lookUp(KILLED_BY_ZOMBIES), "killed by"));
    }

    /**
     * Bug: an air icon drawn as an empty gap
     */
    @Test
    void t489_blockWithoutItemHasNoIcon() {
        assertEquals(Optional.of(new StatColumn(FIRE_MINED, text("block.minecraft.fire"), text("stat_type.minecraft.mined"), null, ValueFormat.of(Form.NUMBER), "minecraft", "minecraft")),
                catalog.lookUp(FIRE_MINED));
    }

    /**
     * Bug: the stat of a mod's type over a registry of its own, which had a column in v0.5, lost because {@code about} knows no such object
     */
    @Test
    void t732_modsTypeOverItsOwnRegistryStillHasAColumn() {
        String drunk = "testmod.drunk:minecraft.swiftness";

        assertAll(
                () -> assertEquals(Optional.of(new StatColumn(drunk, text("minecraft.swiftness"), text("stat_type.testmod.drunk"), null, ValueFormat.of(Form.NUMBER), "testmod", "minecraft")),
                        catalog.lookUp(drunk), "column"),
                () -> assertTrue(catalog.generalStats().stream().noneMatch(stat -> stat.statId().startsWith("testmod.drunk:")), "not in the general stats"),
                () -> assertTrue(catalog.objectStats().stream().noneMatch(stat -> stat.statId().startsWith("testmod.drunk:")), "not in the object stats"),
                () -> assertTrue(catalog.mobStats().stream().noneMatch(stat -> stat.statId().startsWith("testmod.drunk:")), "not in the mob stats"));
    }

    /**
     * Bug: damage shown ten times too large; a distance written in centimetres; a modded formatter crashing
     */
    @Test
    void t707_valueFormatFromTheFormatter(@TempDir Path dir) {
        ClientSettings settings = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warning -> {
            throw new AssertionError("unexpected settings warning: " + warning);
        });
        StatFormatters formatters = new StatFormatters(settings, StatText::key);
        ValueFormat damage = formatOfStat(DAMAGE_DEALT);
        StatFormatter modded = value -> "modded " + value;

        assertAll(() -> assertEquals(new ValueFormat(Form.DECIMALS, 1, null), damage, "damage dealt"),
                () -> assertEquals("1,234.5", formatters.formatterFor(damage).format(12_345), "damage dealt, written"),
                () -> assertEquals(new ValueFormat(Form.TIME, 0, null), formatOfStat(PLAY_TIME), "play time"),
                () -> assertEquals(new ValueFormat(Form.DISTANCE, 0, null), formatOfStat(WALK_ONE_CM), "walk one cm"),
                () -> assertEquals(new ValueFormat(Form.NUMBER, 0, null), formatOfStat(JUMPS), "jumps"),
                () -> assertEquals(new ValueFormat(Form.NUMBER, 0, null), StatCatalog.formatOf(modded), "a mod's own formatter"));
    }

    /**
     * Finds how the catalog's column of a stat is written.
     *
     * @param statId the ID of a stat the game knows
     * @return the column's format
     */
    private ValueFormat formatOfStat(String statId) {
        return catalog.lookUp(statId).orElseThrow().format();
    }

    /**
     * Bug: an unknown stat crashing the frame, or a warning per frame; a column that stays "–" because the server refuses the alias
     */
    @Test
    void t491_unknownStatWarnsOnce() {
        // Without the stats of a server, an unknown ID may be one of the next server's
        catalog.onHello(hello());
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

    /**
     * Bug: the last server's stats shown on the next; a mod's stat without its fallback, icon, unit or mod
     */
    @Test
    void t698_generalApiStatFromTheHello() {
        StatDescription balance = new StatDescription(Identifier.parse(BALANCE), StatKind.GAUGE, BALANCE_NAME, MONEY, COINS, null, Identifier.parse("minecraft:gold_ingot"));
        Optional<StatColumn> beforeHello = catalog.lookUp(BALANCE);
        catalog.onHello(hello(balance));
        Optional<StatColumn> afterHello = catalog.lookUp(BALANCE);
        catalog.onServerLeft();
        Optional<StatColumn> afterLeaving = catalog.lookUp(BALANCE);
        catalog.onHello(hello(general(QUESTS)));
        Optional<StatColumn> onAnotherServer = catalog.lookUp(BALANCE);

        assertAll(() -> assertEquals(Optional.empty(), beforeHello, "before the hello"),
                () -> assertEquals(Optional.of(new StatColumn(BALANCE, BALANCE_NAME, MONEY, "minecraft:gold_ingot", COINS, "examplemod", "examplemod")), afterHello, "after the hello"),
                () -> assertEquals(Optional.empty(), afterLeaving, "after leaving"), () -> assertEquals(Optional.empty(), onAnotherServer, "after a hello without it"));
    }

    /**
     * Bug: an API stat that stands apart from the same item's other stats, so the picker shows it under another name; an icon of air; a mob's icon lost; an item drawn with another's icon
     */
    @Test
    void t699_apiStatAboutAnObjectNamedAfterIt() {
        try (RegistryTags<?> items = RegistryTags.of(BuiltInRegistries.ITEM).fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE, Items.WOODEN_PICKAXE)) {
            catalog.onHello(hello(about("examplemod:mined_with", StatAbout.items(ItemTags.PICKAXES), null), about("examplemod:smelted", StatAbout.block(Blocks.FIRE), null),
                    about("examplemod:tamed", StatAbout.mob(EntityTypes.ZOMBIE), "minecraft:bone"), about("examplemod:fed", StatAbout.mob(EntityTypes.COW), null),
                    about("examplemod:polished", StatAbout.item(Items.DIAMOND), "minecraft:emerald")));
            String pickaxe = "examplemod.mined_with:minecraft.diamond_pickaxe";
            Optional<StatColumn> minecraftsPickaxe = catalog.lookUp(DIAMOND_PICKAXE_USED);

            assertAll(
                    () -> assertEquals(
                            Optional.of(
                                    new StatColumn(pickaxe, text("item.minecraft.diamond_pickaxe"), MINED_WITH, "minecraft:diamond_pickaxe", ValueFormat.of(Form.NUMBER), "examplemod", "minecraft")),
                            catalog.lookUp(pickaxe), "a pickaxe in the tag"),
                    () -> assertEquals(minecraftsPickaxe.orElseThrow().name(), catalog.lookUp(pickaxe).orElseThrow().name(), "the same name as Minecraft's stat of the item"),
                    () -> assertEquals(Optional.empty(), catalog.lookUp("examplemod.mined_with:minecraft.diamond_sword"), "a sword, not in the tag"),
                    () -> assertEquals(
                            Optional.of(new StatColumn("examplemod.smelted:minecraft.fire", text("block.minecraft.fire"), MINED_WITH, null, ValueFormat.of(Form.NUMBER), "examplemod", "minecraft")),
                            catalog.lookUp("examplemod.smelted:minecraft.fire"), "fire, a block without an item"),
                    () -> assertEquals(Optional.of(
                            new StatColumn("examplemod.tamed:minecraft.zombie", text("entity.minecraft.zombie"), MINED_WITH, "minecraft:bone", ValueFormat.of(Form.NUMBER), "examplemod", "minecraft")),
                            catalog.lookUp("examplemod.tamed:minecraft.zombie"), "a mob with an icon"),
                    () -> assertEquals(
                            Optional.of(new StatColumn("examplemod.fed:minecraft.cow", text("entity.minecraft.cow"), MINED_WITH, null, ValueFormat.of(Form.NUMBER), "examplemod", "minecraft")),
                            catalog.lookUp("examplemod.fed:minecraft.cow"), "a mob without an icon"),
                    () -> assertEquals("minecraft:diamond", catalog.lookUp("examplemod.polished:minecraft.diamond").orElseThrow().iconItemId(), "an item with another item as icon"));
        }
    }

    /**
     * Bug: the game's 8,000 columns built again for each server; the stats of the last server in the picker; the server's stats out of its order
     */
    @Test
    void t700_listsHoldTheGamesStatsThenTheServers() {
        try (RegistryTags<?> items = RegistryTags.of(BuiltInRegistries.ITEM).fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE, Items.WOODEN_PICKAXE)) {
            List<StatColumn> generalBefore = catalog.generalStats();
            List<StatColumn> objectBefore = catalog.objectStats();
            List<StatColumn> mobBefore = catalog.mobStats();

            catalog.onHello(hello(general(QUESTS), about("examplemod:polished", StatAbout.item(Items.DIAMOND), null), about("examplemod:tamed", StatAbout.mob(EntityTypes.ZOMBIE), null),
                    general(BALANCE), about("examplemod:mined_with", StatAbout.items(ItemTags.PICKAXES), null), about("examplemod:fed", StatAbout.mob(EntityTypes.COW), null)));
            List<StatColumn> general = catalog.generalStats();
            List<StatColumn> object = catalog.objectStats();
            List<StatColumn> mob = catalog.mobStats();
            catalog.onServerLeft();

            assertAll(() -> assertGamePartKept(generalBefore, general, "general"), () -> assertGamePartKept(objectBefore, object, "object"), () -> assertGamePartKept(mobBefore, mob, "mob"),
                    () -> assertEquals(List.of(QUESTS, BALANCE), statIds(general.subList(generalBefore.size(), general.size())), "general: the server's part"),
                    // Each description's objects in registry order: the wooden pickaxe before the diamond one
                    () -> assertEquals(List.of("examplemod.polished:minecraft.diamond", "examplemod.mined_with:minecraft.wooden_pickaxe", "examplemod.mined_with:minecraft.diamond_pickaxe"),
                            statIds(object.subList(objectBefore.size(), object.size())), "object: the server's part"),
                    () -> assertEquals(List.of("examplemod.tamed:minecraft.zombie", "examplemod.fed:minecraft.cow"), statIds(mob.subList(mobBefore.size(), mob.size())), "mob: the server's part"),
                    () -> assertEquals(generalBefore, catalog.generalStats(), "general after leaving"), () -> assertGamePartKept(generalBefore, catalog.generalStats(), "general after leaving"),
                    () -> assertEquals(objectBefore, catalog.objectStats(), "object after leaving"), () -> assertGamePartKept(objectBefore, catalog.objectStats(), "object after leaving"),
                    () -> assertEquals(mobBefore, catalog.mobStats(), "mob after leaving"), () -> assertGamePartKept(mobBefore, catalog.mobStats(), "mob after leaving"));
        }
    }

    /**
     * Bug: a column that stays missing after {@code /reload}; a view told before the catalog has the new stats, which then keeps the old columns; a view told although nothing changed
     */
    @Test
    void t701_saysOnceWhenTheServersStatsChanged() {
        List<Optional<StatColumn>> answers = new ArrayList<>();
        // What a view sees when it looks the stat up again while it is told
        onStatsChanged = () -> answers.add(catalog.lookUp(QUESTS));

        catalog.lookUp(QUESTS);
        catalog.generalStats();
        catalog.objectStats();
        catalog.mobStats();
        int beforeHello = statsChanges;
        catalog.onHello(hello(general(QUESTS)));
        int afterHello = statsChanges;
        catalog.lookUp(QUESTS);
        catalog.generalStats();
        catalog.objectStats();
        catalog.mobStats();
        int afterLookUps = statsChanges;
        catalog.onTagsUpdated();
        int afterTags = statsChanges;
        catalog.onServerLeft();
        int afterLeaving = statsChanges;

        assertAll(() -> assertEquals(0, beforeHello, "lookUp and the lists before a hello"), () -> assertEquals(1, afterHello, "onHello"),
                () -> assertEquals(1, afterLookUps, "lookUp and the lists after a hello"), () -> assertEquals(2, afterTags, "onTagsUpdated"), () -> assertEquals(3, afterLeaving, "onServerLeft"),
                () -> assertEquals(List.of(true, true, false), answers.stream().map(Optional::isPresent).toList(), "the new answer while told"));
    }

    /**
     * Bug: a column that stays missing after {@code /reload} added an item to a tag; the picker without it
     */
    @Test
    void t701_tagsUpdatedFindTheNewMembers() {
        String sword = "examplemod.mined_with:minecraft.diamond_sword";
        try (RegistryTags<Item> items = RegistryTags.of(BuiltInRegistries.ITEM).fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE)) {
            catalog.onHello(hello(about("examplemod:mined_with", StatAbout.items(ItemTags.PICKAXES), null)));
            Optional<StatColumn> before = catalog.lookUp(sword);
            long listedBefore = count(catalog.objectStats(), sword);

            items.fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE, Items.DIAMOND_SWORD);
            catalog.onTagsUpdated();

            assertAll(() -> assertEquals(Optional.empty(), before, "before the reload"), () -> assertEquals(0, listedBefore, "listed before the reload"),
                    () -> assertTrue(catalog.lookUp(sword).isPresent(), "found after the reload"), () -> assertEquals(1, count(catalog.objectStats(), sword), "listed after the reload"));
        }
    }

    /**
     * Bug: a warning per hello or per server; an ID remembered as unknown forever
     */
    @Test
    void t702_unknownApiStatWarnedOnceUntilAServerHasIt() {
        catalog.onHello(hello(general(QUESTS)));
        catalog.lookUp(GONE);
        catalog.lookUp(GONE);
        catalog.onHello(hello(general(QUESTS)));
        Optional<StatColumn> afterSecondHello = catalog.lookUp(GONE);
        // Another server, which lacks it too
        catalog.onServerLeft();
        catalog.onHello(hello());
        catalog.lookUp(GONE);
        catalog.onHello(hello(general(GONE)));
        Optional<StatColumn> onAServerWithIt = catalog.lookUp(GONE);

        assertAll(() -> assertEquals(Optional.empty(), afterSecondHello, "after the second hello"), () -> assertEquals(1, warnings.size(), "one warning in all: " + warnings),
                () -> assertTrue(warnings.getFirst().contains(GONE), "the warning names the ID: " + warnings.getFirst()),
                () -> assertEquals(GONE, onAServerWithIt.orElseThrow().statId(), "found on a server that has it"));
    }

    /**
     * Bug: a warning in the title screen about a stat that the next server has; an ID looked up before a hello never warned about; the stats of a server left coming back with the tags of the next
     * join
     */
    @Test
    void t729_noWarningWithoutTheStatsOfAServer() {
        Optional<StatColumn> beforeHello = catalog.lookUp(GONE);
        Optional<StatColumn> minecraftsBeforeHello = catalog.lookUp(UNKNOWN);
        catalog.onHello(hello());
        catalog.onServerLeft();
        Optional<StatColumn> afterLeaving = catalog.lookUp(GONE);
        catalog.lookUp(UNKNOWN);
        List<String> warningsWithoutServer = List.copyOf(warnings);
        catalog.onHello(hello());
        catalog.lookUp(GONE);
        catalog.lookUp(GONE);
        // At a join, the tags arrive before the hello: the server left must not come back with them
        catalog.onHello(hello(general(QUESTS)));
        catalog.onServerLeft();
        catalog.onTagsUpdated();
        Optional<StatColumn> leftServersAfterTags = catalog.lookUp(QUESTS);

        assertAll(() -> assertEquals(Optional.empty(), beforeHello, "before any hello"), () -> assertEquals(Optional.empty(), minecraftsBeforeHello, "Minecraft's form, before any hello"),
                () -> assertEquals(Optional.empty(), afterLeaving, "after leaving"), () -> assertEquals(List.of(), warningsWithoutServer, "no warning without a server's stats"),
                () -> assertEquals(Optional.empty(), leftServersAfterTags, "the left server's stat, after leaving and new tags"),
                () -> assertEquals(1, warnings.size(), "one warning after a hello without it: " + warnings), () -> assertTrue(warnings.getFirst().contains(GONE), warnings.getFirst()));
    }

    /**
     * Bug: a modified server that renames Minecraft's stats; a picker row twice
     */
    @Test
    void t731_minecraftsStatWinsOverTheServers() {
        Optional<StatColumn> jumps = catalog.lookUp(JUMPS);
        Optional<StatColumn> diamondOre = catalog.lookUp(DIAMOND_ORE_MINED);
        catalog.onHello(hello(general("minecraft.custom:minecraft.jump"), about("minecraft:mined", StatAbout.block(Blocks.DIAMOND_ORE), null)));

        assertAll(() -> assertEquals(jumps, catalog.lookUp(JUMPS), "general"), () -> assertEquals(diamondOre, catalog.lookUp(DIAMOND_ORE_MINED), "about a block"),
                () -> assertEquals(1, count(catalog.generalStats(), JUMPS), "general listed once"), () -> assertEquals(1, count(catalog.objectStats(), DIAMOND_ORE_MINED), "block listed once"),
                () -> assertEquals(List.of(), warnings, "warnings"));
    }

    /**
     * Bug: the statistics of mods that do not know Scoreline missing in the picker, listed twice, or filed under Minecraft
     */
    @Test
    void t726_modsWithoutScorelineListedWithTheirIds() {
        List<List<StatColumn>> lists = List.of(catalog.generalStats(), catalog.objectStats(), catalog.mobStats());

        assertAll(() -> assertListedOnceIn(0, lists, "minecraft.custom:testmod.gems_polished", "testmod", "testmod"),
                () -> assertListedOnceIn(1, lists, "minecraft.mined:testmod.gem_ore", "minecraft", "testmod"),
                () -> assertListedOnceIn(1, lists, "testmod.placed:minecraft.diamond_ore", "testmod", "minecraft"),
                () -> assertListedOnceIn(1, lists, "testmod.placed:testmod.gem_ore", "testmod", "testmod"), () -> assertListedOnceIn(1, lists, "minecraft.crafted:testmod.gem", "minecraft", "testmod"),
                () -> assertListedOnceIn(1, lists, "testmod.enchanted:testmod.gem", "testmod", "testmod"),
                () -> assertListedOnceIn(2, lists, "testmod.tamed:minecraft.zombie", "testmod", "minecraft"));
    }

    /**
     * Checks that a stat is listed once in the list it belongs to and in no other, with the mods it comes from, and that the lookup gives the listed column.
     *
     * @param listIndex the index of its list: 0 general, 1 object, 2 mob
     * @param lists the three lists, in that order
     * @param statId the stat's ID
     * @param modId the mod its type comes from
     * @param objectModId the mod its object comes from
     */
    private void assertListedOnceIn(int listIndex, List<List<StatColumn>> lists, String statId, String modId, String objectModId) {
        for (int i = 0; i < lists.size(); i++) {
            assertEquals(i == listIndex ? 1 : 0, count(lists.get(i), statId), statId + " in list " + i);
        }
        StatColumn listed = lists.get(listIndex).stream().filter(stat -> stat.statId().equals(statId)).findFirst().orElseThrow();
        assertAll(() -> assertEquals(modId, listed.modId(), statId + ": modId"), () -> assertEquals(objectModId, listed.objectModId(), statId + ": objectModId"),
                () -> assertEquals(Optional.of(listed), catalog.lookUp(statId), statId + ": looked up"));
    }

    /**
     * Bug: Minecraft's stats labelled in the picker; the name of the mod installed here winning over the server's; the name of the last server or hello shown after leaving it or a new hello; null for
     * an unknown mod
     */
    @Test
    void t703_modNameFromTheHelloElseInstalledElseTheId() {
        String installedBeforeHello = catalog.modNameOf("examplemod");
        catalog.onHello(helloWithMods(List.of(new ModName("examplemod", "Example Mod"), new ModName("servermod", "Server Mod")), general(QUESTS)));
        String fromTheHello = catalog.modNameOf("examplemod");
        String onlyOnTheServer = catalog.modNameOf("servermod");
        String onlyInstalled = catalog.modNameOf("othermod");
        String neither = catalog.modNameOf("unknownmod");
        String minecraft = catalog.modNameOf("minecraft");
        // A new hello on the same server, as after a language change, without the server's own mod
        catalog.onHello(helloWithMods(List.of(new ModName("examplemod", "Example Mod")), general(QUESTS)));
        String afterHelloWithout = catalog.modNameOf("servermod");
        catalog.onServerLeft();

        assertAll(() -> assertEquals("Example Mod (installed)", installedBeforeHello, "installed, before a hello"), () -> assertEquals("Example Mod", fromTheHello, "in the hello and installed"),
                () -> assertEquals("Server Mod", onlyOnTheServer, "only in the hello"), () -> assertEquals("Other Mod", onlyInstalled, "only installed"),
                () -> assertEquals("unknownmod", neither, "neither: its ID"), () -> assertEquals("", minecraft, "Minecraft, although installed"),
                () -> assertEquals("servermod", afterHelloWithout, "after a hello without it: its ID"),
                () -> assertEquals("Example Mod (installed)", catalog.modNameOf("examplemod"), "installed, after leaving"),
                () -> assertEquals("servermod", catalog.modNameOf("servermod"), "only on the server left: its ID"));
    }

    /**
     * Bug: a column marked as left out on a server without Scoreline, or in the main menu; the marker missing after a hello without stats or after {@code /reload}; kept after leaving
     */
    @Test
    void t738_serverStatsKnownFromAHelloUntilLeaving() {
        boolean beforeHello = catalog.hasServerStats();
        // At a join the tags arrive before the hello, and on a server without Scoreline no hello follows
        catalog.onTagsUpdated();
        boolean tagsWithoutHello = catalog.hasServerStats();
        catalog.onHello(hello());
        boolean afterEmptyHello = catalog.hasServerStats();
        catalog.onTagsUpdated();
        boolean afterTags = catalog.hasServerStats();
        catalog.onServerLeft();

        assertAll(() -> assertFalse(beforeHello, "before any hello"), () -> assertFalse(tagsWithoutHello, "tags without a hello"), () -> assertTrue(afterEmptyHello, "after a hello without stats"),
                () -> assertTrue(afterTags, "after onTagsUpdated"), () -> assertFalse(catalog.hasServerStats(), "after onServerLeft"));
    }
}
