package io.github.foursource.scoreline.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatAbout.Scope;
import io.github.foursource.scoreline.api.StatAbout.Sort;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatFormat;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;

public class TranslatedStatsTest {
    private static final String DONE = "stat.questmod.done";
    private static final String GOLD = "stat.questmod.gold";

    private final FakeLanguageFiles files = new FakeLanguageFiles();
    /** Every warning so far, in order. */
    private final List<String> warnings = new ArrayList<>();

    /** Fills vanilla's registries: without them there is no item for an icon. */
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * Makes a general definition.
     *
     * @param id its ID
     * @param nameKey the key of its name
     * @return the definition
     */
    private static StatDefinition general(String id, String nameKey) {
        return StatDefinition.general(Identifier.parse(id), nameKey, StatKind.COUNTER, player -> 0).build();
    }

    /**
     * Makes the translated stats of some definitions, with {@link #files}, on a server without any mod's display name.
     *
     * @param definitions the definitions
     * @return the translated stats
     */
    private TranslatedStats translatedStats(StatDefinition... definitions) {
        return new TranslatedStats(List.of(definitions), files, modId -> Optional.empty(), warnings::add);
    }

    /**
     * Gives the names of the definitions in a language.
     *
     * @param stats the stats whose definitions to name
     * @param language the language
     * @return each definition's name, in order
     */
    private static List<StatText> namesIn(TranslatedStats stats, String language) {
        return stats.descriptionsIn(language).stream().map(StatDescription::name).toList();
    }

    /**
     * Bug: a field of the definition lost or mixed up on the way into the hello
     */
    @Test
    void t689_descriptionSaysWhatTheDefinitionSays() {
        files.with("questmod", "en_us", Map.of(GOLD, "Gold Earned", "type.money", "Money", "unit.gold", "%s g", "type.ridden", "Time Ridden", "type.walked", "Walked With", DONE, "Quests Done"));
        TranslatedStats stats = translatedStats(
                StatDefinition.general(Identifier.parse("questmod:gold"), GOLD, StatKind.GAUGE, player -> 0).typeKey("type.money").format(StatFormat.decimals(2).unitKey("unit.gold"))
                        .icon(Items.GOLD_INGOT).build(),
                StatDefinition.about(StatAbout.everyMob(), Identifier.parse("questmod:ridden"), "type.ridden", StatKind.COUNTER, (player, mob) -> 0).format(StatFormat.time()).build(),
                StatDefinition.about(StatAbout.items(ItemTags.SWORDS), Identifier.parse("questmod:walked"), "type.walked", StatKind.COUNTER, (player, item) -> 0).format(StatFormat.distance()).build(),
                general("questmod:done", DONE));

        List<StatDescription> expected = List.of(
                new StatDescription(Identifier.parse("questmod:gold"), StatKind.GAUGE, new StatText(GOLD, "Gold Earned"), new StatText("type.money", "Money"),
                        new ValueFormat(Form.DECIMALS, 2, new StatText("unit.gold", "%s g")), null, Identifier.parse("minecraft:gold_ingot")),
                new StatDescription(Identifier.parse("questmod:ridden"), StatKind.COUNTER, null, new StatText("type.ridden", "Time Ridden"), new ValueFormat(Form.TIME, 0, null),
                        new StatTarget(Sort.MOB, Scope.EVERY, null), null),
                new StatDescription(Identifier.parse("questmod:walked"), StatKind.COUNTER, null, new StatText("type.walked", "Walked With"), ValueFormat.of(Form.DISTANCE),
                        new StatTarget(Sort.ITEM, Scope.TAG, Identifier.parse("minecraft:swords")), null),
                new StatDescription(Identifier.parse("questmod:done"), StatKind.COUNTER, new StatText(DONE, "Quests Done"), null, ValueFormat.of(Form.NUMBER), null, null));
        assertEquals(expected, stats.descriptionsIn("en_us"));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: one missing translation hiding the name or taking the whole language along; the key sent as a text; a warning per player, per language or per stat
     */
    @Test
    void t689_missingTextsFallBackToEnglishThenToNone() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done", GOLD, "Gold Earned")).with("questmod", "de_de", Map.of(DONE, "Erledigte Quests"));
        // One key neither file has is used once, the other one twice
        TranslatedStats stats = translatedStats(general("questmod:done", DONE), general("questmod:gold", GOLD), general("questmod:gone", "stat.questmod.gone"),
                general("questmod:lost", "stat.questmod.lost"), general("questmod:lost_again", "stat.questmod.lost"));

        StatText gone = new StatText("stat.questmod.gone", null);
        StatText lost = new StatText("stat.questmod.lost", null);
        assertEquals(List.of(new StatText(DONE, "Erledigte Quests"), new StatText(GOLD, "Gold Earned"), gone, lost, lost), namesIn(stats, "de_de"));
        assertEquals(List.of(new StatText(DONE, "Quests Done"), new StatText(GOLD, "Gold Earned"), gone, lost, lost), namesIn(stats, "en_us"));

        assertEquals(2, warnings.size(), () -> "one for each key, however many languages and stats lack it: " + warnings);
        assertTrue(warnings.get(0).contains("stat.questmod.gone"), () -> warnings.get(0));
        assertTrue(warnings.get(1).contains("stat.questmod.lost"), () -> warnings.get(1));
    }

    /**
     * Bug: every mod's English file read at each server start, or again for each language, although no player needs its texts
     */
    @Test
    void t689_englishIsReadOnceAndOnlyWhenNeeded() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done", GOLD, "Gold Earned")).with("questmod", "de_de", Map.of(DONE, "Erledigte Quests", GOLD, "Verdientes Gold"))
                .with("questmod", "fr_fr", Map.of(DONE, "Quêtes terminées")).with("questmod", "es_es", Map.of(GOLD, "Oro ganado"));
        TranslatedStats stats = translatedStats(general("questmod:done", DONE), general("questmod:gold", GOLD));
        assertEquals(List.of(), files.reads, "before the first player");

        stats.descriptionsIn("de_de");
        assertEquals(List.of("questmod/de_de"), files.reads, "German has every text");

        stats.descriptionsIn("fr_fr");
        assertEquals(List.of("questmod/de_de", "questmod/fr_fr", "questmod/en_us"), files.reads, "French lacks one");

        stats.descriptionsIn("es_es");
        stats.descriptionsIn("en_us");
        assertEquals(List.of("questmod/de_de", "questmod/fr_fr", "questmod/en_us", "questmod/es_es"), files.reads, "English is known by now");
    }

    /**
     * Bug: the key shown in place of the English name, because a translation tool wrote an empty text for what nobody has translated yet
     */
    @Test
    void t689_emptyTextCountsAsMissing() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done", GOLD, "")).with("questmod", "de_de", Map.of(DONE, "", GOLD, ""));
        TranslatedStats stats = translatedStats(general("questmod:done", DONE), general("questmod:gold", GOLD));

        assertEquals(List.of(new StatText(DONE, "Quests Done"), new StatText(GOLD, null)), namesIn(stats, "de_de"));
        assertEquals(1, warnings.size(), warnings::toString);
        assertTrue(warnings.getFirst().contains(GOLD), warnings::getFirst);
    }

    /**
     * Bug: every player's join reading the language files again
     */
    @Test
    void t689_languageIsBuiltOnce() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done")).with("questmod", "de_de", Map.of(DONE, "Erledigte Quests"));
        TranslatedStats stats = translatedStats(general("questmod:done", DONE));
        List<StatDescription> german = stats.descriptionsIn("de_de");
        List<StatDescription> english = stats.descriptionsIn("en_us");
        files.reads.clear();

        assertSame(german, stats.descriptionsIn("de_de"));
        assertSame(english, stats.descriptionsIn("en_us"));
        assertEquals(List.of(), files.reads);
    }

    /**
     * Bug: a warning for a correct mod that uses one of Minecraft's keys, which every client knows
     */
    @Test
    void t690_minecraftsKeysNeedNoText() {
        files.with("minecraft", "en_us", Map.of("item.minecraft.bow", "Bow")).with("questmod", "en_us", Map.of(DONE, "Quests Done"));
        TranslatedStats stats = translatedStats(general("questmod:bow", "item.minecraft.bow"), general("questmod:done", DONE));

        assertEquals(List.of(new StatText("item.minecraft.bow", null), new StatText(DONE, "Quests Done")), namesIn(stats, "en_us"));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: Minecraft's English file with its thousands of texts read on every server, although no mod lacks a text
     */
    @Test
    void t690_minecraftsFileIsReadOnlyForAMissingKey() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done"));

        translatedStats(general("questmod:done", DONE)).descriptionsIn("en_us");

        assertEquals(List.of("questmod/en_us"), files.reads);
    }

    /**
     * Bug: Minecraft's texts looked up and sent for the client, which has them in the player's language anyway
     */
    @Test
    void t690_minecraftsTextsAreNeverSent() {
        files.with("minecraft", "en_us", Map.of("item.minecraft.bow", "Bow", DONE, "Not this one")).with("minecraft", "de_de", Map.of("item.minecraft.bow", "Bogen", DONE, "Nicht dieser"))
                .with("questmod", "de_de", Map.of("stat.questmod.other", "Andere"));
        TranslatedStats stats = translatedStats(general("questmod:bow", "item.minecraft.bow"), general("questmod:done", DONE));

        List<StatText> none = List.of(new StatText("item.minecraft.bow", null), new StatText(DONE, null));
        assertEquals(none, namesIn(stats, "en_us"));
        assertEquals(none, namesIn(stats, "de_de"));
    }

    /**
     * Bug: the texts of one mod shown for another mod's stat with the same key
     */
    @Test
    void t690_eachModHasItsOwnTexts() {
        files.with("questmod", "en_us", Map.of("stat.done", "Quests Done")).with("shopmod", "en_us", Map.of("stat.done", "Deals Done"));
        TranslatedStats stats = translatedStats(general("questmod:done", "stat.done"), general("shopmod:done", "stat.done"));

        assertEquals(List.of(new StatText("stat.done", "Quests Done"), new StatText("stat.done", "Deals Done")), namesIn(stats, "en_us"));
    }

    /**
     * Bug: memory filled by made-up languages, a list for each
     */
    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = { "xx_xx", "../../a", "DE_DE", "" })
    void t691_languageWithoutAFileGetsTheEnglishList(String language) {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done")).with("questmod", "de_de", Map.of(DONE, "Erledigte Quests"));
        TranslatedStats stats = translatedStats(general("questmod:done", DONE));

        assertSame(stats.descriptionsIn("en_us"), stats.descriptionsIn(language));
        assertNotSame(stats.descriptionsIn("en_us"), stats.descriptionsIn("de_de"), "a language with a file");
    }

    /**
     * Bug: a made-up language remembered as one without a file, which fills the memory as well
     */
    @Test
    void t691_languageWithoutAFileIsNotRemembered() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done"));
        TranslatedStats stats = translatedStats(general("questmod:done", DONE));
        stats.descriptionsIn("xx_xx");
        files.reads.clear();

        stats.descriptionsIn("xx_xx");

        // Looked for again, so nothing was kept about it
        assertTrue(files.reads.contains("questmod/xx_xx"), files.reads::toString);
    }

    /**
     * Gives texts at and over the limit of a name, with what the hello sends for each.
     *
     * @return the case's name, the text in the file, and the text sent
     */
    static Stream<Arguments> textsAndWhatIsSent() {
        // The sign for "cut" takes 3 of the 80 bytes, so 77 stay for the text
        return Stream.of(Arguments.of("80 bytes", "a".repeat(80), "a".repeat(80)), //
                Arguments.of("81 bytes", "a".repeat(81), "a".repeat(77) + "…"), //
                Arguments.of("80 bytes in 28 characters", "aa" + "钻".repeat(26), "aa" + "钻".repeat(26)), //
                Arguments.of("a character of 3 bytes up to the cut", "a".repeat(74) + "钻钻钻", "a".repeat(74) + "钻…"), //
                Arguments.of("the cut 1 byte into a character", "a".repeat(76) + "钻钻", "a".repeat(76) + "…"), //
                Arguments.of("the cut 2 bytes into a character", "a".repeat(75) + "钻钻", "a".repeat(75) + "…"), //
                Arguments.of("the cut in a surrogate pair", "a".repeat(75) + "💎💎", "a".repeat(75) + "…"), //
                Arguments.of("a surrogate pair up to the cut", "a".repeat(73) + "💎💎", "a".repeat(73) + "💎…"));
    }

    /**
     * Bug: a replacement character at the end; a text one byte too long for the decoder, which ends the connection; a limit counted in characters
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("textsAndWhatIsSent")
    void t692_longTextsAreCutAtAWholeCharacter(String name, String text, String expected) {
        files.with("questmod", "en_us", Map.of(DONE, text, "type.quests", text));
        TranslatedStats stats = translatedStats(StatDefinition.general(Identifier.parse("questmod:done"), DONE, StatKind.COUNTER, player -> 0).typeKey("type.quests").build());

        StatDescription description = stats.descriptionsIn("en_us").getFirst();

        assertEquals(new StatText(DONE, expected), description.name());
        assertEquals(new StatText("type.quests", expected), description.type());
        assertEquals(List.of(), warnings);
    }

    /**
     * Makes a general definition with a unit.
     *
     * @param id its ID
     * @param unitKey the key of its unit
     * @return the definition
     */
    private static StatDefinition withUnit(String id, String unitKey) {
        return StatDefinition.general(Identifier.parse(id), DONE, StatKind.COUNTER, player -> 0).format(StatFormat.number().unitKey(unitKey)).build();
    }

    /**
     * Gives the units of the definitions in a language.
     *
     * @param stats the stats whose units to give
     * @param language the language
     * @return each definition's unit, in order
     */
    private static List<StatText> unitsIn(TranslatedStats stats, String language) {
        return stats.descriptionsIn(language).stream().map(description -> description.format().unit()).toList();
    }

    /**
     * Bug: a unit without the number sent; the good English one not used; a warning per stat or per player
     */
    @Test
    void t735_unusableUnitFallsBackToEnglish() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done", "unit.gold", "%s gold")).with("questmod", "de_de", Map.of("unit.gold", "Gold"));
        TranslatedStats stats = translatedStats(withUnit("questmod:done", "unit.gold"), withUnit("questmod:earned", "unit.gold"));

        StatText english = new StatText("unit.gold", "%s gold");
        assertEquals(List.of(english, english), unitsIn(stats, "de_de"));
        assertEquals(List.of(english, english), unitsIn(stats, "de_de"), "asked again");
        assertEquals(1, warnings.size(), warnings::toString);
        assertTrue(warnings.getFirst().contains("unit.gold") && warnings.getFirst().contains("assets/questmod/lang/de_de.json"), warnings::getFirst);
    }

    /**
     * Bug: an unusable English unit sent all the same, or warned about a second time as a missing one
     */
    @Test
    void t735_unusableEnglishUnitIsLeftOut() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done", "unit.gold", "gold")).with("questmod", "de_de", Map.of(DONE, "Erledigte Quests"));
        TranslatedStats stats = translatedStats(withUnit("questmod:done", "unit.gold"));

        List<StatText> none = List.of(new StatText("unit.gold", null));
        assertEquals(none, unitsIn(stats, "de_de"));
        assertEquals(none, unitsIn(stats, "en_us"));
        assertEquals(1, warnings.size(), warnings::toString);
        assertTrue(warnings.getFirst().contains("unit.gold") && warnings.getFirst().contains("assets/questmod/lang/en_us.json"), warnings::getFirst);
    }

    /**
     * Bug: a unit cut through its {@code %s}; a limit counted in characters; a unit one byte too long for the decoder, which ends the connection
     */
    @Test
    void t735_unitsOverTheLimitAreLeftOutAndNotCut() {
        String longest = "%s" + "u".repeat(14);
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done", "unit.16", longest, "unit.17", "%s" + "u".repeat(15), "unit.17_in_7", "%s" + "钻".repeat(5)));
        TranslatedStats stats = translatedStats(withUnit("questmod:a", "unit.16"), withUnit("questmod:b", "unit.17"), withUnit("questmod:c", "unit.17_in_7"));

        assertEquals(List.of(new StatText("unit.16", longest), new StatText("unit.17", null), new StatText("unit.17_in_7", null)), unitsIn(stats, "en_us"));
        assertEquals(2, warnings.size(), warnings::toString);
    }

    /**
     * Bug: a missing or an empty unit called an unusable one, or not warned about at all
     */
    @Test
    void t735_missingUnitsGetTheWarningOfAnyMissingText() {
        files.with("questmod", "en_us", Map.of(DONE, "Quests Done", "unit.empty", ""));
        TranslatedStats stats = translatedStats(withUnit("questmod:a", "unit.missing"), withUnit("questmod:b", "unit.empty"));

        assertEquals(List.of(new StatText("unit.missing", null), new StatText("unit.empty", null)), unitsIn(stats, "en_us"));
        assertEquals(2, warnings.size(), warnings::toString);
        assertTrue(warnings.stream().allMatch(warning -> warning.contains("has no text for")), warnings::toString);
    }

    /**
     * Bug: a mod listed once per stat, in another order at each start, or left out because the server does not know it
     */
    @Test
    void t694_listsEachModOnce() {
        Map<String, String> names = Map.of("questmod", "Quest Mod", "shopmod", "The Shop");
        TranslatedStats stats = new TranslatedStats(
                List.of(general("shopmod:sold", DONE), general("questmod:done", DONE), general("shopmod:bought", DONE), general("datapack:points", DONE), general("questmod:failed", DONE)), files,
                modId -> Optional.ofNullable(names.get(modId)), warnings::add);

        assertEquals(List.of(new ModName("shopmod", "The Shop"), new ModName("questmod", "Quest Mod"), new ModName("datapack", "datapack")), stats.mods());
    }

    /**
     * Bug: a mod's name one byte too long for the decoder, which ends the connection of every player
     */
    @Test
    void t694_longModNamesAreCut() {
        Map<String, String> names = Map.of("questmod", "q".repeat(64), "shopmod", "s".repeat(65));
        TranslatedStats stats = new TranslatedStats(List.of(general("questmod:done", DONE), general("shopmod:sold", DONE)), files, modId -> Optional.ofNullable(names.get(modId)), warnings::add);

        assertEquals(List.of(new ModName("questmod", "q".repeat(64)), new ModName("shopmod", "s".repeat(61) + "…")), stats.mods());
    }
}
