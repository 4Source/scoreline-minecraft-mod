package io.github.foursource.scoreline.api;

import static io.github.foursource.scoreline.net.payload.ExceptionAssertions.assertThrowsWithMessage;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.IdentifierException;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class StatDefinitionTest {
    /** The namespace of the mod that defines the stats. */
    private static final String MOD = "testmod";
    /** The ID of a stat whose ID is not what the test is about. */
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MOD, "quests");
    /** 64 characters, the longest key allowed, with the first and the last allowed character in it. */
    private static final String LONGEST_KEY = "!" + "k".repeat(62) + "~";

    /** Fills vanilla's registries: without them no item or block has an ID. */
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * Makes an ID of an exact length.
     *
     * @param length its characters in all, with the namespace and the colon
     * @return the ID
     */
    private static Identifier idOfLength(int length) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD, "a".repeat(length - MOD.length() - 1));
        assertEquals(length, id.toString().length(), "length of the test's own ID");
        return id;
    }

    /**
     * Starts a general stat whose values do not matter.
     *
     * @param id its ID
     * @param nameKey its name's key
     * @return the builder
     */
    private static StatDefinition.Builder general(Identifier id, String nameKey) {
        return StatDefinition.general(id, nameKey, StatKind.COUNTER, player -> 0);
    }

    /**
     * Starts a stat about something whose values do not matter.
     *
     * @param about what it is about
     * @param typeKey its type's key
     * @return the builder
     */
    private static StatDefinition.Builder about(StatAbout<?> about, String typeKey) {
        return StatDefinition.about(about, ID, typeKey, StatKind.COUNTER, (player, object) -> 0);
    }

    /**
     * Runs a check while an item has another ID. No vanilla item has an ID as long as the limit, and a new item would stay in the registry for every later test, so a vanilla one is renamed and gets
     * its own name back.
     *
     * @param item the item
     * @param id the ID the registry gives for it meanwhile
     * @param check the check
     * @throws Throwable what the check throws, or when Minecraft's registries changed inside
     */
    private static void withItemId(Item item, Identifier id, Executable check) throws Throwable {
        Holder<Item> holder = BuiltInRegistries.ITEM.wrapAsHolder(item);
        Field key = Holder.Reference.class.getDeclaredField("key");
        key.setAccessible(true);
        Object ownKey = key.get(holder);
        key.set(holder, ResourceKey.create(Registries.ITEM, id));
        try {
            assertEquals(id, BuiltInRegistries.ITEM.getKey(item), "the item's ID during the check");
            check.execute();
        }
        finally {
            key.set(holder, ownKey);
        }
    }

    /**
     * Bug: two fields swapped; a default missing
     */
    @Test
    void t662_generalStatWithNothingElseSet() {
        StatDefinition quests = StatDefinition.general(ID, "stat.testmod.quests", StatKind.GAUGE, player -> 42).build();
        assertAll(() -> assertEquals(ID, quests.id(), "id"), () -> assertEquals("stat.testmod.quests", quests.nameKey(), "nameKey"), () -> assertEquals(StatKind.GAUGE, quests.kind(), "kind"),
                () -> assertNull(quests.typeKey(), "typeKey"), () -> assertNull(quests.icon(), "icon"), () -> assertNull(quests.about(), "about"),
                () -> assertEquals(StatFormat.Form.NUMBER, quests.format().form(), "format: form"), () -> assertEquals(0, quests.format().decimalPlaces(), "format: decimalPlaces"),
                () -> assertNull(quests.unitKey(), "unitKey"), () -> assertEquals(42, quests.valueOf(null, null), "valueOf"));
    }

    /**
     * Bug: the item lost on the way to the mod
     */
    @Test
    void t663_valueFunctionGetsTheItem() {
        StatAbout<Item> pickaxes = StatAbout.items(ItemTags.PICKAXES);
        StatDefinition used = StatDefinition.about(pickaxes, ID, "stat_type.testmod.used", StatKind.GAUGE, (player, item) -> item == Items.DIAMOND_PICKAXE ? 7 : 3).build();
        assertAll(() -> assertEquals(7, used.valueOf(null, Items.DIAMOND_PICKAXE), "diamond pickaxe"), () -> assertEquals(3, used.valueOf(null, Items.IRON_PICKAXE), "iron pickaxe"),
                () -> assertEquals(ID, used.id(), "id"), () -> assertEquals(StatKind.GAUGE, used.kind(), "kind"), () -> assertSame(pickaxes, used.about(), "about"),
                () -> assertNull(used.nameKey(), "nameKey"), () -> assertEquals("stat_type.testmod.used", used.typeKey(), "typeKey"));
    }

    /**
     * Bug: a definition larger than the hello's calculation allows, because its own ID or its tag's is too long
     */
    @Test
    void t664_idsUpTo64Characters() {
        Identifier longest = idOfLength(64);
        Identifier tooLong = idOfLength(65);
        StatAbout<Item> longestTag = StatAbout.items(TagKey.create(Registries.ITEM, longest));
        StatAbout<Item> tooLongTag = StatAbout.items(TagKey.create(Registries.ITEM, tooLong));
        assertAll(() -> assertEquals(longest, general(longest, "name").build().id(), "64"),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, tooLong.toString(), () -> general(tooLong, "name")),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, tooLong.toString(),
                        () -> StatDefinition.about(StatAbout.everyItem(), tooLong, "type", StatKind.COUNTER, (player, item) -> 0)),
                () -> assertSame(longestTag, about(longestTag, "type").build().about(), "tag of 64"),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, ID.toString(), () -> about(tooLongTag, "type")));
    }

    /**
     * Bug: a definition larger than the hello's calculation allows, because its icon's ID is too long
     *
     * @throws Throwable when a check fails
     */
    @Test
    void t664_iconIdsUpTo64Characters() throws Throwable {
        StatDefinition.Builder builder = general(ID, "name");
        withItemId(Items.STICK, idOfLength(64), () -> assertSame(Items.STICK, builder.icon(Items.STICK).build().icon(), "icon of 64"));
        withItemId(Items.STICK, idOfLength(65), () -> assertThrowsWithMessage(IllegalArgumentException.class, ID.toString(), () -> builder.icon(Items.STICK)));
    }

    /**
     * Bug: the key limit off by one; the first or the last printable character refused
     */
    @Test
    void t664_keysUpTo64CharactersAreKept() {
        StatFormat withUnit = StatFormat.number().unitKey(LONGEST_KEY);
        StatDefinition stat = general(ID, "name").format(withUnit).build();
        assertAll(() -> assertEquals(64, LONGEST_KEY.length(), "length of the test's own key"), () -> assertEquals(LONGEST_KEY, general(ID, LONGEST_KEY).build().nameKey(), "name"),
                () -> assertEquals(LONGEST_KEY, general(ID, "name").typeKey(LONGEST_KEY).build().typeKey(), "type of a general stat"),
                () -> assertEquals(LONGEST_KEY, about(StatAbout.everyItem(), LONGEST_KEY).build().typeKey(), "type of a stat about something"),
                () -> assertSame(withUnit, stat.format(), "format with the unit"), () -> assertEquals(LONGEST_KEY, stat.unitKey(), "unit"));
    }

    /**
     * Bug: a definition larger than the hello's calculation allows; a key of characters that take more than one byte
     *
     * @param key the key
     */
    @ParameterizedTest
    @ValueSource(strings = { "", "with space", "ä", "kkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkkk" })
    void t664_badKeysAreRefused(String key) {
        StatFormat withUnit = StatFormat.number().unitKey(key);
        assertAll(() -> assertThrowsWithMessage(IllegalArgumentException.class, ID.toString(), () -> general(ID, key)),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, ID.toString(), () -> general(ID, "name").typeKey(key)),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, ID.toString(), () -> about(StatAbout.everyItem(), key)),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, ID.toString(), () -> general(ID, "name").format(withUnit)));
    }

    /**
     * Bug: only the part the mod wrote checked, not the longer key built from it
     */
    @Test
    void t664_builtKeysUpTo64Characters() {
        String longestType = "t".repeat(64 - "stat_type.testmod.".length());
        String longestUnit = "u".repeat(64 - "unit.testmod.".length());
        StatFormat tooLongUnit = StatFormat.number().unit(longestUnit + "u");
        assertAll(() -> assertEquals("stat_type.testmod." + longestType, general(ID, "name").type(longestType).build().typeKey(), "type of 64"),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, "stat_type.testmod." + longestType + "t", () -> general(ID, "name").type(longestType + "t")),
                () -> assertEquals("unit.testmod." + longestUnit, general(ID, "name").format(StatFormat.number().unit(longestUnit)).build().unitKey(), "unit of 64"),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, "unit.testmod." + longestUnit + "u", () -> general(ID, "name").format(tooLongUnit)));
    }

    /**
     * Bug: an option silently ignored
     */
    @Test
    void t668_optionsThatContradictTheStatAreRefused() {
        StatAbout<?> item = StatAbout.item(Items.DIAMOND_PICKAXE);
        StatAbout<?> block = StatAbout.block(Blocks.DIAMOND_ORE);
        assertAll(() -> assertThrows(IllegalStateException.class, () -> about(item, "type").type("other"), "type"),
                () -> assertThrows(IllegalStateException.class, () -> about(item, "type").typeKey("other"), "typeKey"),
                () -> assertThrows(IllegalStateException.class, () -> about(item, "type").icon(Items.STICK), "icon: item"),
                () -> assertThrows(IllegalStateException.class, () -> about(block, "type").icon(Items.STICK), "icon: block"),
                () -> assertThrows(IllegalArgumentException.class, () -> general(ID, "name").icon(Blocks.FIRE), "icon: a block without an item"));
    }

    /**
     * Bug: the icon refused or lost where nothing else gives one
     */
    @Test
    void t668_iconOfMobAndGeneralStatIsKept() {
        assertAll(() -> assertSame(Items.STICK, about(StatAbout.mob(EntityTypes.ZOMBIE), "type").icon(Items.STICK).build().icon(), "mob"),
                () -> assertSame(Items.DIAMOND_ORE, general(ID, "name").icon(Blocks.DIAMOND_ORE).build().icon(), "general, from a block"));
    }

    /**
     * Bug: a finished stat changed by further calls on its builder
     */
    @Test
    void t668_builtStatKeepsItsOptions() {
        StatDefinition.Builder builder = general(ID, "name");
        StatDefinition first = builder.build();
        builder.typeKey("type").format(StatFormat.distance()).icon(Items.STICK);
        assertAll(() -> assertNull(first.typeKey(), "typeKey"), () -> assertEquals(StatFormat.Form.NUMBER, first.format().form(), "format"), () -> assertNull(first.icon(), "icon"));
    }

    /**
     * Bug: a key built in another pattern than the language files use; the kind or the value function lost on the way
     */
    @Test
    void t733_generalStatBuildsItsIdAndKey() {
        StatDefinition quests = StatDefinition.general(MOD, "quests", StatKind.GAUGE, player -> 42).build();
        assertAll(() -> assertEquals("testmod:quests", quests.id().toString(), "id"), () -> assertEquals("stat.testmod.quests", quests.nameKey(), "nameKey"),
                () -> assertNull(quests.typeKey(), "typeKey"), () -> assertNull(quests.about(), "about"), () -> assertEquals(StatKind.GAUGE, quests.kind(), "kind"),
                () -> assertEquals(42, quests.valueOf(null, null), "valueOf"));
    }

    /**
     * Bug: the type's key built in the pattern of a name; the item lost on the way to the mod
     */
    @Test
    void t733_statAboutSomethingBuildsItsIdAndKey() {
        StatAbout<Item> pickaxes = StatAbout.items(ItemTags.PICKAXES);
        StatDefinition used = StatDefinition.about(pickaxes, MOD, "used", StatKind.GAUGE, (player, item) -> item == Items.DIAMOND_PICKAXE ? 7 : 3).build();
        assertAll(() -> assertEquals("testmod:used", used.id().toString(), "id"), () -> assertEquals("stat_type.testmod.used", used.typeKey(), "typeKey"), () -> assertNull(used.nameKey(), "nameKey"),
                () -> assertSame(pickaxes, used.about(), "about"), () -> assertEquals(StatKind.GAUGE, used.kind(), "kind"),
                () -> assertEquals(7, used.valueOf(null, Items.DIAMOND_PICKAXE), "diamond pickaxe"), () -> assertEquals(3, used.valueOf(null, Items.IRON_PICKAXE), "iron pickaxe"));
    }

    /**
     * Bug: the type's key without the namespace of the stat; the first type kept instead of the last
     */
    @Test
    void t733_typeTakesTheNamespaceOfTheStat() {
        assertAll(() -> assertEquals("stat_type.testmod.reputation", general(ID, "name").type("reputation").build().typeKey(), "type"),
                () -> assertEquals("stat_type.testmod.reputation", general(ID, "name").typeKey("whole").type("reputation").build().typeKey(), "type after typeKey"),
                () -> assertEquals("whole", general(ID, "name").type("reputation").typeKey("whole").build().typeKey(), "typeKey after type"));
    }

    /**
     * Bug: a shared format that keeps the first mod's namespace
     */
    @Test
    void t733_sharedFormatGivesEachModItsOwnUnitKey() {
        StatFormat coins = StatFormat.number().unit("coins");
        StatDefinition first = StatDefinition.general(MOD, "balance", StatKind.GAUGE, player -> 0).format(coins).build();
        StatDefinition second = StatDefinition.general("othermod", "balance", StatKind.GAUGE, player -> 0).format(coins).build();
        assertAll(() -> assertEquals("unit.testmod.coins", first.unitKey(), "first mod"), () -> assertEquals("unit.othermod.coins", second.unitKey(), "second mod"));
    }

    /**
     * Bug: a built key longer than the limit accepted, because only the ID is checked
     */
    @Test
    void t733_idsWhoseBuiltKeyFits() {
        Identifier general = idOfLength(59);
        Identifier generalTooLong = idOfLength(60);
        Identifier about = idOfLength(54);
        Identifier aboutTooLong = idOfLength(55);
        assertAll(() -> assertEquals(64, StatDefinition.general(MOD, general.getPath(), StatKind.COUNTER, player -> 0).build().nameKey().length(), "general: key of an ID of 59"),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, "stat.testmod." + generalTooLong.getPath(),
                        () -> StatDefinition.general(MOD, generalTooLong.getPath(), StatKind.COUNTER, player -> 0)),
                () -> assertEquals(64, StatDefinition.about(StatAbout.everyItem(), MOD, about.getPath(), StatKind.COUNTER, (player, item) -> 0).build().typeKey().length(),
                        "about: key of an ID of 54"),
                () -> assertThrowsWithMessage(IllegalArgumentException.class, "stat_type.testmod." + aboutTooLong.getPath(),
                        () -> StatDefinition.about(StatAbout.everyItem(), MOD, aboutTooLong.getPath(), StatKind.COUNTER, (player, item) -> 0)));
    }

    /**
     * Bug: a namespace no ID can have silently changed or accepted
     */
    @Test
    void t733_namespaceWithACapitalIsRefused() {
        assertAll(() -> assertThrows(IdentifierException.class, () -> StatDefinition.general("TestMod", "quests", StatKind.COUNTER, player -> 0), "general"),
                () -> assertThrows(IdentifierException.class, () -> StatDefinition.about(StatAbout.everyItem(), "TestMod", "used", StatKind.COUNTER, (player, item) -> 0), "about"));
    }
}
