package io.github.foursource.scoreline.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.foursource.scoreline.CapturedLog;
import io.github.foursource.scoreline.RegistryTags;
import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.client.ui.text.GameRegistries;
import io.github.foursource.scoreline.net.wire.StatTarget;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class ServerStatsTest {
    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    private static final String TIME_SINCE_DEATH = "minecraft.custom:minecraft.time_since_death";
    private static final String TIME_SINCE_REST = "minecraft.custom:minecraft.time_since_rest";
    private static final String STONE_MINED = "minecraft.mined:minecraft.stone";

    private static Stat<?> deaths;
    private static Stat<?> timeSinceDeath;
    private static Stat<?> timeSinceRest;
    private static Stat<?> stoneMined;

    private final FakeGameServer game = new FakeGameServer();
    private final RecordedWarnings warnings = new RecordedWarnings();
    private final FakePlayer a = new FakePlayer(new UUID(0, 0xa), Set.of(), Map.of(deaths, 1, timeSinceDeath, 2, timeSinceRest, 3, stoneMined, 4));
    private final FakePlayer b = new FakePlayer(new UUID(0, 0xb), Set.of(), Map.of(deaths, 11, timeSinceDeath, 12, timeSinceRest, 13, stoneMined, 14));

    /** Fills the registries with vanilla's entries and those of another mod, so the lookup finds the real {@link Stat} objects and items. */
    @BeforeAll
    static void loadRegistries() {
        GameRegistries.load();
        deaths = Stats.CUSTOM.get(Stats.DEATHS);
        timeSinceDeath = Stats.CUSTOM.get(Stats.TIME_SINCE_DEATH);
        timeSinceRest = Stats.CUSTOM.get(Stats.TIME_SINCE_REST);
        stoneMined = Stats.BLOCK_MINED.get(Blocks.STONE);
    }

    /**
     * Makes a general definition whose value is the same for both players.
     *
     * @param id its ID
     * @param value the value
     * @return the definition
     */
    private StatDefinition general(String id, long value) {
        return answering(StatDefinition.general(Identifier.parse(id), "stat.name", StatKind.COUNTER, player -> 0).build(), value);
    }

    /**
     * Makes a definition about items or blocks whose value is the same for both players and every object.
     *
     * @param id its ID
     * @param about the items or blocks
     * @param value the value
     * @return the definition
     */
    private StatDefinition about(String id, StatAbout<?> about, long value) {
        return answering(StatDefinition.about(about, Identifier.parse(id), "stat.type", StatKind.COUNTER, (player, object) -> 0).build(), value);
    }

    /**
     * Gives a definition a value for both players.
     *
     * @param definition the definition
     * @param value the value
     * @return the definition
     */
    private StatDefinition answering(StatDefinition definition, long value) {
        game.setApiValue(a, definition, () -> value);
        game.setApiValue(b, definition, () -> value);
        return definition;
    }

    /**
     * Makes the lookup, with a clock that stands still.
     *
     * @param definitions the definitions of the mods, in order
     * @return the lookup
     */
    private ServerStats<FakePlayer> statsOf(StatDefinition... definitions) {
        return new ServerStats<>(game, List.of(definitions), warnings, () -> 0);
    }

    /**
     * Asserts that a stat is found under its own ID, and what it answers for both players.
     *
     * @param stats the lookup
     * @param id the stat's ID
     * @param kind the expected kind
     * @param valueOfA the expected value of {@link #a}
     * @param valueOfB the expected value of {@link #b}
     */
    private void assertAnswers(ServerStats<FakePlayer> stats, String id, StatKind kind, long valueOfA, long valueOfB) {
        ServerStat<FakePlayer> stat = stats.find(id).orElseThrow(() -> new AssertionError(id + " was not found"));
        assertEquals(id, stat.id());
        assertEquals(kind, stat.kind(), () -> "kind of " + id);
        List<List<Long>> rows = List.of(new ArrayList<>(), new ArrayList<>());
        stat.appendValues(List.of(a, b), rows);
        assertEquals(List.of(List.of(valueOfA), List.of(valueOfB)), rows, () -> "values of " + id);
    }

    /**
     * Asserts that the lookup keeps a first definition and leaves out a later one, with one warning that names it and its mod.
     *
     * @param kept the first definition, a good one
     * @param leftOut the later one
     * @return the lookup, for further checks
     */
    private ServerStats<FakePlayer> assertLeftOut(StatDefinition kept, StatDefinition leftOut) {
        warnings.all.clear();
        ServerStats<FakePlayer> stats = statsOf(kept, leftOut);
        List<StatDefinition> definitions = stats.definitions();
        assertEquals(1, definitions.size(), () -> "definitions besides " + leftOut.id());
        // Two definitions with one ID look alike, so the object decides
        assertSame(kept, definitions.getFirst());
        warnings.assertOneAboutStat(leftOut.id().toString(), leftOut.id().getNamespace());
        return stats;
    }

    /**
     * Bug: players swapped; a lookup per request
     */
    @Test
    void t669_generalStatAnswersPerPlayerAndIsKept() {
        StatDefinition done = StatDefinition.general(Identifier.parse("questmod:done"), "stat.name", StatKind.GAUGE, player -> 0).build();
        game.setApiValue(a, done, () -> 5);
        game.setApiValue(b, done, () -> 8);
        ServerStats<FakePlayer> stats = statsOf(done);

        assertAnswers(stats, "questmod:done", StatKind.GAUGE, 5, 8);
        assertEquals(List.of(new FakeGameServer.ApiRead(a, done, null), new FakeGameServer.ApiRead(b, done, null)), game.apiReads);
        assertSame(stats.find("questmod:done").orElseThrow(), stats.find("questmod:done").orElseThrow());
        assertEquals(Optional.empty(), stats.find("questmod:other"));
    }

    /**
     * Bug: the wrapper changing Minecraft's answers; a reset of "time since" recorded as a loss later
     */
    @Test
    void t670_minecraftStatsKeepTheirValues() {
        ServerStats<FakePlayer> stats = statsOf();

        assertAnswers(stats, DEATHS, StatKind.COUNTER, 1, 11);
        assertAnswers(stats, TIME_SINCE_DEATH, StatKind.GAUGE, 2, 12);
        assertAnswers(stats, TIME_SINCE_REST, StatKind.GAUGE, 3, 13);
        assertAnswers(stats, STONE_MINED, StatKind.COUNTER, 4, 14);
        assertSame(stats.find(DEATHS).orElseThrow(), stats.find(DEATHS).orElseThrow());
    }

    /**
     * Bug: a stat for an item outside the tag; an alias the client files under another name; a malformed name throwing on the server thread; a reload ignored
     */
    @Test
    void t671_aboutStatFollowsItsTag() {
        try (RegistryTags<Item> tags = RegistryTags.of(BuiltInRegistries.ITEM).fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE, Items.AIR)) {
            StatDefinition used = about("x:used", StatAbout.items(ItemTags.PICKAXES), 6);
            ServerStats<FakePlayer> stats = statsOf(used);

            assertAnswers(stats, "x.used:minecraft.diamond_pickaxe", StatKind.COUNTER, 6, 6);
            assertEquals(List.of(new FakeGameServer.ApiRead(a, used, Items.DIAMOND_PICKAXE), new FakeGameServer.ApiRead(b, used, Items.DIAMOND_PICKAXE)), game.apiReads, "asked for the item");
            for (String unknown : List.of("x.used:minecraft.diamond_sword", "x.used:diamond_pickaxe", "x.used:minecraft.air", "x.used:minecraft.no_such_item", "x.used:Minecraft.diamond_pickaxe",
                    "x.used:", "x.used", "x:used", "x.other:minecraft.diamond_pickaxe")) {
                assertEquals(Optional.empty(), stats.find(unknown), unknown);
            }

            tags.fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE, Items.DIAMOND_SWORD);
            assertAnswers(stats, "x.used:minecraft.diamond_sword", StatKind.COUNTER, 6, 6);
        }
    }

    /**
     * Bug: a mod replacing "Deaths" or "Times Used", or the stats of an earlier definition
     */
    @Test
    void t676_definitionOfATakenIdIsLeftOut() {
        StatDefinition good = general("questmod:done", 5);

        assertAnswers(assertLeftOut(good, general(DEATHS, 99)), DEATHS, StatKind.COUNTER, 1, 11);
        assertLeftOut(good, about("minecraft:used", StatAbout.everyItem(), 99));
        assertAnswers(assertLeftOut(good, general("questmod:done", 99)), "questmod:done", StatKind.COUNTER, 5, 5);
        StatDefinition sold = about("shopmod:sold", StatAbout.everyItem(), 7);
        assertAnswers(assertLeftOut(sold, about("shopmod:sold", StatAbout.everyItem(), 99)), "shopmod.sold:minecraft.bow", StatKind.COUNTER, 7, 7);
    }

    /**
     * Bug: a mod hiding the stats of another mod's stat type, because only the IDs are compared and not what the stats' IDs begin with
     */
    @Test
    void t676_definitionThatBeginsLikeAStatTypeIsLeftOut() {
        // Its stats would begin with testmod.jobs.done, as those of the stat type testmod:jobs.done do
        ServerStats<FakePlayer> stats = assertLeftOut(general("questmod:done", 5), about("testmod.jobs:done", StatAbout.everyItem(), 99));

        assertEquals(Optional.empty(), stats.find("testmod.jobs.done:minecraft.bow"));
        assertEquals("testmod.jobs.done:minecraft.swiftness", stats.find("testmod.jobs.done:minecraft.swiftness").orElseThrow().id());
    }

    /**
     * Bug: a general stat whose ID looks like that of a stat about an item hiding it, without a word to the admin
     */
    @Test
    void t676_generalStatWithTheIdOfAnItemsStat() {
        String bowsSold = "shopmod.sold:minecraft.bow";
        StatDefinition everyItem = about("shopmod:sold", StatAbout.everyItem(), 1);
        StatDefinition looksLikeBow = general(bowsSold, 2);

        assertAnswers(assertLeftOut(everyItem, looksLikeBow), bowsSold, StatKind.COUNTER, 1, 1);

        warnings.all.clear();
        ServerStats<FakePlayer> generalFirst = statsOf(looksLikeBow, everyItem);
        assertEquals(List.of(looksLikeBow, everyItem), generalFirst.definitions());
        assertAnswers(generalFirst, bowsSold, StatKind.COUNTER, 2, 2);
        assertAnswers(generalFirst, "shopmod.sold:minecraft.diamond_sword", StatKind.COUNTER, 1, 1);
        warnings.assertOneNaming("shopmod:sold");
    }

    /**
     * Bug: a shop's second item refused, because it has the first one's ID
     */
    @Test
    void t677_oneIdForSeveralItems() {
        StatDefinition sword = about("shopmod:sold", StatAbout.item(Items.DIAMOND_SWORD), 1);
        StatDefinition bow = about("shopmod:sold", StatAbout.item(Items.BOW), 2);
        ServerStats<FakePlayer> stats = statsOf(sword, bow);

        assertEquals(List.of(sword, bow), stats.definitions());
        assertAnswers(stats, "shopmod.sold:minecraft.diamond_sword", StatKind.COUNTER, 1, 1);
        assertAnswers(stats, "shopmod.sold:minecraft.bow", StatKind.COUNTER, 2, 2);
        assertEquals(List.of(), warnings.all);
    }

    /**
     * Bug: an item of two definitions answered by the later one, or the admin not told that one of them never answers for it
     */
    @Test
    void t677_sharedItemBelongsToTheFirst() {
        try (RegistryTags<Item> tags = RegistryTags.of(BuiltInRegistries.ITEM).fill(ItemTags.PICKAXES, Items.WOODEN_PICKAXE, Items.DIAMOND_PICKAXE)) {
            StatDefinition tag = about("shopmod:sold", StatAbout.items(ItemTags.PICKAXES), 1);
            StatDefinition item = about("shopmod:sold", StatAbout.item(Items.DIAMOND_PICKAXE), 2);

            ServerStats<FakePlayer> tagFirst = statsOf(tag, item);
            assertEquals(List.of(tag, item), tagFirst.definitions());
            assertAnswers(tagFirst, "shopmod.sold:minecraft.diamond_pickaxe", StatKind.COUNTER, 1, 1);
            warnings.assertOneNaming("shopmod:sold");

            warnings.all.clear();
            ServerStats<FakePlayer> itemFirst = statsOf(item, tag);
            assertEquals(List.of(item, tag), itemFirst.definitions());
            assertAnswers(itemFirst, "shopmod.sold:minecraft.diamond_pickaxe", StatKind.COUNTER, 2, 2);
            assertAnswers(itemFirst, "shopmod.sold:minecraft.wooden_pickaxe", StatKind.COUNTER, 1, 1);
            warnings.assertOneNaming("shopmod:sold");
        }
    }

    /**
     * Bug: an item and a block of the same name taken for two stats, so the admin is not told that one of them never answers
     */
    @Test
    void t677_itemAndBlockOfOneNameAreOneStat() {
        StatDefinition item = about("shopmod:sold", StatAbout.item(Items.STONE), 1);
        StatDefinition block = about("shopmod:sold", StatAbout.block(Blocks.STONE), 2);

        ServerStats<FakePlayer> stats = statsOf(item, block);

        assertEquals(List.of(item, block), stats.definitions());
        assertAnswers(stats, "shopmod.sold:minecraft.stone", StatKind.COUNTER, 1, 1);
        warnings.assertOneNaming("shopmod:sold");
    }

    /**
     * Bug: a general stat and one about items refused for sharing an ID, although their stats have different ones
     */
    @Test
    void t677_generalAndAboutStatShareAnId() {
        ServerStats<FakePlayer> stats = statsOf(general("shopmod:sold", 1), about("shopmod:sold", StatAbout.item(Items.BOW), 2));

        assertAnswers(stats, "shopmod:sold", StatKind.COUNTER, 1, 1);
        assertAnswers(stats, "shopmod.sold:minecraft.bow", StatKind.COUNTER, 2, 2);
        assertEquals(List.of(), warnings.all);
    }

    /**
     * The ways a definition can be about an object, for T-724: one, a tag or every one, of items, blocks and mobs, with an object of Minecraft and one of another mod. A mod's mob is missing, see
     * {@link GameRegistries}.
     *
     * @return what the definition is about, an object it includes, and one of the same sort that it does not include, or null for every one
     */
    static Stream<Arguments> waysToBeAbout() {
        GameRegistries.load();
        Item gem = BuiltInRegistries.ITEM.getValue(Identifier.parse("testmod:gem"));
        Block gemOre = BuiltInRegistries.BLOCK.getValue(Identifier.parse("testmod:gem_ore"));
        return Stream.of(Arguments.of(StatAbout.item(Items.BOW), Items.BOW, gem), Arguments.of(StatAbout.item(gem), gem, Items.BOW),
                Arguments.of(StatAbout.items(ItemTags.PICKAXES), Items.DIAMOND_PICKAXE, Items.BOW), Arguments.of(StatAbout.items(ItemTags.PICKAXES), gem, Items.BOW),
                Arguments.of(StatAbout.everyItem(), Items.BOW, null), Arguments.of(StatAbout.everyItem(), gem, null), Arguments.of(StatAbout.block(Blocks.STONE), Blocks.STONE, gemOre),
                Arguments.of(StatAbout.block(gemOre), gemOre, Blocks.STONE), Arguments.of(StatAbout.blocks(BlockTags.LOGS), Blocks.OAK_LOG, Blocks.STONE),
                Arguments.of(StatAbout.blocks(BlockTags.LOGS), gemOre, Blocks.STONE), Arguments.of(StatAbout.everyBlock(), Blocks.STONE, null), Arguments.of(StatAbout.everyBlock(), gemOre, null),
                Arguments.of(StatAbout.mob(EntityTypes.ZOMBIE), EntityTypes.ZOMBIE, EntityTypes.PIG), Arguments.of(StatAbout.mobs(EntityTypeTags.UNDEAD), EntityTypes.ZOMBIE, EntityTypes.PIG),
                Arguments.of(StatAbout.everyMob(), EntityTypes.PLAYER, null));
    }

    /**
     * Bug: one way to define a stat that the server never answers, or objects of other mods refused
     *
     * @param about what the definition is about
     * @param object an object it includes
     * @param other an object it does not include, or null when it is about every one
     */
    @ParameterizedTest
    @MethodSource("waysToBeAbout")
    void t724_everyWayToBeAboutAnObject(StatAbout<?> about, Object object, @Nullable Object other) {
        Item gem = BuiltInRegistries.ITEM.getValue(Identifier.parse("testmod:gem"));
        Block gemOre = BuiltInRegistries.BLOCK.getValue(Identifier.parse("testmod:gem_ore"));
        try (RegistryTags<Item> items = RegistryTags.of(BuiltInRegistries.ITEM).fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE, gem);
                RegistryTags<Block> blocks = RegistryTags.of(BuiltInRegistries.BLOCK).fill(BlockTags.LOGS, Blocks.OAK_LOG, gemOre);
                RegistryTags<EntityType<?>> mobs = RegistryTags.of(BuiltInRegistries.ENTITY_TYPE).fill(EntityTypeTags.UNDEAD, EntityTypes.ZOMBIE)) {
            StatDefinition definition = about("shopmod:sold", about, 7);
            ServerStats<FakePlayer> stats = statsOf(definition);

            assertEquals(List.of(definition), stats.definitions());
            assertAnswers(stats, "shopmod.sold:" + StatTarget.nameOf(object), StatKind.COUNTER, 7, 7);
            assertEquals(List.of(new FakeGameServer.ApiRead(a, definition, object), new FakeGameServer.ApiRead(b, definition, object)), game.apiReads, "asked for the object");
            if (other != null) {
                assertEquals(Optional.empty(), stats.find("shopmod.sold:" + StatTarget.nameOf(other)), "not included");
            }
            assertEquals(List.of(), warnings.all);
        }
    }

    /**
     * Bug: the statistics of mods that do not know Scoreline lost with the new lookup
     */
    @Test
    void t725_statsOfModsWithoutTheApi() {
        Block gemOre = BuiltInRegistries.BLOCK.getValue(Identifier.parse("testmod:gem_ore"));
        StatType<Block> placed = blockType(Identifier.parse("testmod:placed"));
        Map<String, Stat<?>> byId = Map.of("minecraft.mined:testmod.gem_ore", Stats.BLOCK_MINED.get(gemOre), "testmod.placed:minecraft.stone", placed.get(Blocks.STONE),
                "testmod.placed:testmod.gem_ore", placed.get(gemOre), "minecraft.custom:testmod.gems_polished",
                Stats.CUSTOM.get(BuiltInRegistries.CUSTOM_STAT.getValue(Identifier.parse("testmod:gems_polished"))));
        ServerStats<FakePlayer> stats = statsOf();

        byId.forEach((id, stat) -> {
            FakePlayer player = new FakePlayer(new UUID(0, 0xc), Set.of(), Map.of(stat, 21));
            List<List<Long>> rows = List.of(new ArrayList<>());
            ServerStat<FakePlayer> found = stats.find(id).orElseThrow(() -> new AssertionError(id + " was not found"));
            found.appendValues(List.of(player), rows);
            assertEquals(List.of(List.of(21L)), rows, id);
            assertEquals(id, found.id());
            assertEquals(StatKind.COUNTER, found.kind(), id);
        });
        assertEquals(Optional.empty(), stats.find("testmod.placed:testmod.gem"), "an item under a type that counts blocks");
    }

    /**
     * Finds a stat type that counts blocks.
     *
     * @param id its ID
     * @return the type
     */
    @SuppressWarnings("unchecked")
    private static StatType<Block> blockType(Identifier id) {
        StatType<?> type = BuiltInRegistries.STAT_TYPE.getValue(id);
        // A type holds the registry of what it counts, so this one counts blocks
        assertSame(BuiltInRegistries.BLOCK, type.getRegistry());
        return (StatType<Block>) type;
    }

    /**
     * Makes general definitions of one mod.
     *
     * @param mod the mod's ID
     * @param count how many
     * @return the definitions, {@code <mod>:s0} and so on
     */
    private Stream<StatDefinition> definitionsOf(String mod, int count) {
        return IntStream.range(0, count).mapToObj(i -> general(mod + ":s" + i, i));
    }

    /**
     * Bug: a hello beyond the limit, without a word to the admin; the line the smoke test looks for missing
     */
    @Test
    void t678_atMostAThousandDefinitions() {
        StatDefinition[] thousand = Stream.concat(definitionsOf("questmod", 999), definitionsOf("shopmod", 1)).toArray(StatDefinition[]::new);
        try (CapturedLog log = CapturedLog.start()) {
            assertEquals(List.of(thousand), statsOf(thousand).definitions());
            assertEquals(List.of("INFO [scoreline] 1000 API stat definitions from questmod, shopmod"), log.lines());
        }
        assertEquals(List.of(), warnings.all);

        StatDefinition[] tooMany = Stream.concat(definitionsOf("questmod", 1_000), definitionsOf("shopmod", 2)).toArray(StatDefinition[]::new);
        ServerStats<FakePlayer> stats = statsOf(tooMany);
        assertEquals(List.of(tooMany).subList(0, 1_000), stats.definitions());
        warnings.assertOneNaming("shopmod");
        assertEquals(Optional.empty(), stats.find("shopmod:s0"), "left out");
    }

    /**
     * Bug: one warning for all mods over the limit, or a wrong number in it, so an admin does not learn which mods lose stats
     */
    @Test
    void t678_eachModOverTheLimitHasItsWarning() {
        statsOf(Stream.of(definitionsOf("questmod", 1_000), definitionsOf("shopmod", 2), definitionsOf("jobsmod", 3)).flatMap(definitions -> definitions).toArray(StatDefinition[]::new));

        assertEquals(2, warnings.all.size(), () -> "warnings: " + warnings.all);
        assertTrue(warnings.all.getFirst().message().matches(".*\\b3\\b.*jobsmod.*"), () -> "the first warning: " + warnings.all.getFirst());
        assertTrue(warnings.all.getLast().message().matches(".*\\b2\\b.*shopmod.*"), () -> "the second warning: " + warnings.all.getLast());
    }

    /**
     * Bug: a new log line on every server without such a mod
     */
    @Test
    void t678_noDefinitionsWriteNoLine() {
        try (CapturedLog log = CapturedLog.start()) {
            assertEquals(List.of(), statsOf().definitions());
            assertEquals(List.of(), log.lines());
        }
        assertEquals(List.of(), warnings.all);
    }
}
