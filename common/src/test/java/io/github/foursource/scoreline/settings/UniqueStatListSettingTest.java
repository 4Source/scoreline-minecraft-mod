package io.github.foursource.scoreline.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;

public class UniqueStatListSettingTest {
    /** Play time, the first column's default. */
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";
    /** Deaths, the second column's default. */
    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    /** A stat no default column shows. */
    private static final String JUMPS = "minecraft.custom:minecraft.jump";
    /** The prefix of the made-up IDs: a valid type and namespace, so only the path or the length decides. */
    private static final String PREFIX = "minecraft.custom:minecraft.";

    /** Six columns as the client's: play time, deaths, and four empty ones filled in by the constructor. */
    private static final UniqueStatListSetting L = new UniqueStatListSetting("statColumns", List.of(PLAY_TIME, DEATHS, "", "", "", ""), "v0.5");

    /** Every warning the setting gave, in order. */
    private final List<String> warnings = new ArrayList<>();

    /**
     * A valid ID of a given length.
     *
     * @param length the ID's length in characters
     * @return {@link #PREFIX} followed by as many {@code a} as the length needs
     */
    private static String idOfLength(int length) {
        return PREFIX + "a".repeat(length - PREFIX.length());
    }

    /**
     * Distinct valid IDs.
     *
     * @param count how many
     * @return {@code minecraft.custom:minecraft.s0}, {@code …s1} and so on
     */
    private static List<String> distinctIds(int count) {
        return IntStream.range(0, count).mapToObj(i -> PREFIX + "s" + i).toList();
    }

    /**
     * A JSON array of the given items.
     *
     * @param items the items, each added as it is
     * @return the array
     */
    private static JsonArray arrayOf(JsonElement... items) {
        JsonArray array = new JsonArray();
        for (JsonElement item : items) {
            array.add(item);
        }
        return array;
    }

    /**
     * A JSON array of strings, as the file holds them.
     *
     * @param ids the strings
     * @return the array
     */
    private static JsonArray arrayOf(List<String> ids) {
        JsonArray array = new JsonArray();
        ids.forEach(array::add);
        return array;
    }

    /**
     * Asserts that exactly one warning was given and that it contains each given text.
     *
     * @param texts what the warning must name
     */
    private void assertOneWarningNaming(String... texts) {
        assertEquals(1, warnings.size(), "expected one warning, got " + warnings);
        for (String text : texts) {
            assertTrue(warnings.getFirst().contains(text), "the warning should name " + text + ": " + warnings.getFirst());
        }
    }

    /**
     * The bad items of T-476, each put into entry 1 (the second; entries count from 0): malformed IDs, an ID one character too long, and JSON values that are no string.
     *
     * @return one argument per item, with a name for the test report
     */
    static Stream<Arguments> badItems() {
        return Stream.of(Arguments.of("no type", new JsonPrimitive("diamond_ore")), Arguments.of("no namespace", new JsonPrimitive("minecraft.mined:diamond_ore")),
                Arguments.of("upper case", new JsonPrimitive("Minecraft.mined:minecraft.x")), Arguments.of("slash in the type", new JsonPrimitive("minecraft/x.custom:minecraft.a")),
                Arguments.of("257 characters", new JsonPrimitive(idOfLength(Protocol.MAX_STAT_ID_LENGTH + 1))), Arguments.of("number", new JsonPrimitive(42)), Arguments.of("null", JsonNull.INSTANCE),
                Arguments.of("array", new JsonArray()));
    }

    /**
     * The whole values of T-476 that are no array.
     *
     * @return one argument per value, with a name for the test report
     */
    static Stream<Arguments> noArrays() {
        return Stream.of(Arguments.of("number", new JsonPrimitive(42)), Arguments.of("string", new JsonPrimitive("x")), Arguments.of("object", new JsonObject()),
                Arguments.of("null", JsonNull.INSTANCE));
    }

    /**
     * The defaults of T-565 that break the setting's rules.
     *
     * @return one argument per default, with a name for the test report
     */
    static Stream<Arguments> badDefaults() {
        return Stream.of(Arguments.of("an invalid ID", List.of(PLAY_TIME, "a b")), Arguments.of("one ID twice", List.of(PLAY_TIME, "", PLAY_TIME)));
    }

    /**
     * Bug: a valid ID, the longest one or an empty column corrected; a list written as anything but the array it was read from
     */
    @Test
    void t475_readKeepsValidLists() {
        List<String> valid = List.of("minecraft.mined:minecraft.diamond_ore", "minecraft.custom:minecraft.a/b", "", idOfLength(Protocol.MAX_STAT_ID_LENGTH), PLAY_TIME, "");

        // Parsed, as from the file: Gson then gives new strings, so a check by identity (value == "") fails here
        JsonElement parsed = JsonParser.parseString(arrayOf(valid).toString());

        assertEquals(valid, L.read(parsed, warnings::add));
        assertEquals(List.of(), warnings);
        assertEquals(parsed, L.write(valid), "written as the file holds it");
    }

    /**
     * Bug: a malformed or too long ID reaching a request, where the codec throws and the server drops the player; one bad entry discarding the whole list
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("badItems")
    void t476_readClearsABadEntry(String name, JsonElement item) {
        JsonArray array = arrayOf(new JsonPrimitive(DEATHS), item, new JsonPrimitive(JUMPS), new JsonPrimitive(""), new JsonPrimitive(""), new JsonPrimitive(""));

        assertEquals(List.of(DEATHS, "", JUMPS, "", "", ""), L.read(array, warnings::add));
        assertOneWarningNaming("statColumns", "entry 1");
    }

    /**
     * Bug: a value that is no list read as one, or corrected without a warning
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("noArrays")
    void t476_readGivesDefaultForNoArray(String name, JsonElement value) {
        assertEquals(L.defaultValue(), L.read(value, warnings::add));
        assertOneWarningNaming("statColumns");
    }

    /**
     * Bug: the screen's or set's value bypassing the file's rules
     */
    @Test
    void t477_normalizeKeepsTheFileRules() {
        List<String> valid = List.of(DEATHS, "", JUMPS, "", PLAY_TIME, "");
        List<String> eight = distinctIds(8);

        assertEquals(valid, L.normalize(valid), "a valid list");
        assertEquals(List.of(DEATHS, "", "", "", "", ""), L.normalize(List.of(DEATHS, "", "a b", "", "", "")), "an invalid ID in entry 2");
        assertEquals(List.of(DEATHS, JUMPS, "", "", "", ""), L.normalize(List.of(DEATHS, JUMPS, "", "", JUMPS, "")), "jump in entries 1 and 4");
        assertEquals(List.of(DEATHS, JUMPS, "", "", "", ""), L.normalize(List.of(DEATHS, JUMPS, "", "")), "4 entries");
        assertEquals(eight.subList(0, 6), L.normalize(eight), "8 entries");
    }

    /**
     * Bug: a short list (a hand edit) refused as a whole or filled without saying so; one warning per filled entry flooding the log; a seventh column requested
     */
    @Test
    void t564_readFillsShortListsAndCutsLongOnes() {
        assertEquals(List.of(DEATHS, "", "", "", "", ""), L.read(arrayOf(List.of(DEATHS)), warnings::add), "one entry");
        assertOneWarningNaming("statColumns", "5");
        warnings.clear();

        assertEquals(List.of("", "", "", "", "", ""), L.read(new JsonArray(), warnings::add), "no entries");
        assertOneWarningNaming("statColumns", "6");
        warnings.clear();

        List<String> seven = distinctIds(7);
        assertEquals(seven.subList(0, 6), L.read(arrayOf(seven), warnings::add), "seven entries");
        assertOneWarningNaming("statColumns");
    }

    /**
     * Bug: a pick changing other columns
     */
    @Test
    void t525_pickSetsOnlyTheColumn() {
        assertEquals(List.of(PLAY_TIME, DEATHS, JUMPS, "", "", ""), L.pick(L.defaultValue(), 2, JUMPS));
    }

    /**
     * Bug: two columns with one stat, or a lost stat after a swap
     */
    @Test
    void t526_pickOfAnotherColumnsStatSwaps() {
        assertEquals(List.of("", DEATHS, PLAY_TIME, "", "", ""), L.pick(L.defaultValue(), 2, PLAY_TIME), "with an empty column");
        assertEquals(List.of(DEATHS, PLAY_TIME, "", "", "", ""), L.pick(L.defaultValue(), 0, DEATHS), "with a column that has a stat");
    }

    /**
     * Bug: picking the current stat changing the list; clearing treated as a swap with an empty column
     */
    @Test
    void t527_pickOfTheOwnStatOrNone() {
        assertEquals(L.defaultValue(), L.pick(L.defaultValue(), 1, DEATHS), "its own stat");
        assertEquals(List.of("", DEATHS, "", "", "", ""), L.pick(L.defaultValue(), 0, ""), "cleared");
    }

    /**
     * Bug: a default that read would correct itself, so the code names a value the file never keeps
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("badDefaults")
    void t565_constructorRefusesBadDefaults(String name, List<String> defaultValue) {
        assertThrows(IllegalArgumentException.class, () -> new UniqueStatListSetting("statColumns", defaultValue, "v0.5"));
    }

    /**
     * Bug: a valid default refused, so the mod cannot start; several empty columns taken for one ID twice
     */
    @Test
    void t565_constructorKeepsValidDefaults() {
        // Built here, not in a field: a mutant in the constructor must fail a test, not the class's setup
        List<String> valid = List.of(PLAY_TIME, "", DEATHS, "");

        assertEquals(valid, new UniqueStatListSetting("statColumns", valid, "v0.5").defaultValue());
    }
}
