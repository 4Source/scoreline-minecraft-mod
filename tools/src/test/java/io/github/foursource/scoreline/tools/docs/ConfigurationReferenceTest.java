package io.github.foursource.scoreline.tools.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;
import io.github.foursource.scoreline.settings.SettingList;

public class ConfigurationReferenceTest {
    /** A boolean, on by default. */
    private static final BooleanSetting B = new BooleanSetting("flag", true, "v0.4");

    /** An int from 1 to 60 seconds in steps of 1, 2 by default. */
    private static final IntegerSetting I = new IntegerSetting("interval", 2, 1, 60, 1, "scoreline.unit.seconds", "v0.4");

    /** An int from 0 to 100 seconds in steps of 5, 10 by default. */
    private static final IntegerSetting S = new IntegerSetting("stepped", 10, 0, 100, 5, "scoreline.unit.seconds", "v0.4");

    /** An enum whose second constant has an underscore, {@code FIRST} by default. */
    private static final EnumSetting<TestMode> E = new EnumSetting<>("mode", TestMode.class, TestMode.FIRST, "v0.4");

    /** The choices of {@link #E}. */
    enum TestMode {
        FIRST, SECOND_ONE
    }

    private static final String COMMAND = "./gradlew :tools:generateConfigReference";

    /** Shows which key was translated: {@code <key>}. */
    private static final Function<String, String> KEYS = key -> "<" + key + ">";

    /** Real texts for the units and the enum's choices, {@code <key>} for every other key. */
    private static final Function<String, String> TEXTS = key -> Map
            .of("scoreline.unit.seconds", "%s s", "scoreline.setting.mode", "Mode", "scoreline.setting.mode.first", "First", "scoreline.setting.mode.second_one", "Second one")
            .getOrDefault(key, "<" + key + ">");

    private static SettingList listOf(Setting<?>... settings) {
        SettingList.Builder builder = SettingList.builder();
        for (Setting<?> setting : settings) {
            builder.add(setting);
        }
        return builder.build();
    }

    /** The cells of the table's one row: name, key, default, allowed values, since. */
    private static List<String> rowCells(String facts) {
        String row = facts.lines().filter(line -> line.startsWith("|")).toList().get(2);
        String[] cells = row.substring(1, row.length() - 1).split("\\|", -1);
        return Arrays.stream(cells).map(String::strip).toList();
    }

    /** A block with its marker lines and the given content. */
    private static String block(String key, String content) {
        return "<!-- generated " + key + " -->\n" + content + "<!-- /generated -->\n";
    }

    /** The problems {@code update} reports for this page. */
    private static String problems(String page, SettingList settings) {
        return assertThrows(IllegalArgumentException.class, () -> ConfigurationReference.update(page, settings, KEYS)).getMessage();
    }

    /**
     * Bug: columns swapped, names not translated, or a table that MkDocs does not render because it touches a marker line
     */
    @Test
    void t385_rendersABooleanAsOneTableRow() {
        String expected = """

                | Name | Key | Default | Allowed values | Since |
                | --- | --- | --- | --- | --- |
                | <scoreline.setting.flag> | `flag` | `true` | `true`, `false` | v0.4 |

                """;

        assertEquals(expected, ConfigurationReference.renderFacts(B, KEYS));
    }

    /**
     * Bug: the range or the default printed without the unit, min and max swapped, or a step that the screen enforces left out of the docs
     */
    @Test
    void t386_writesIntegersWithTheirUnitAndStep() {
        List<String> interval = rowCells(ConfigurationReference.renderFacts(I, TEXTS));
        assertEquals("2 s", interval.get(2));
        assertEquals("1 s to 60 s", interval.get(3));

        List<String> stepped = rowCells(ConfigurationReference.renderFacts(S, TEXTS));
        assertEquals("0 s to 100 s, in steps of 5 s", stepped.get(3));
    }

    /**
     * Bug: a setting without a unit printed as null or with a placeholder, or its rendering failing on the missing key
     */
    @Test
    void t420_writesAnIntegerWithoutUnitAsTheBareNumber() {
        IntegerSetting count = new IntegerSetting("count", 5, 1, 100, 1, null, "v0.4");

        List<String> cells = rowCells(ConfigurationReference.renderFacts(count, KEYS));

        assertEquals("5", cells.get(2));
        assertEquals("1 to 100", cells.get(3));
    }

    /**
     * Bug: enum values documented in Java's upper case, which the file does not accept
     */
    @Test
    void t400_writesEnumsWithFileValuesAndTheirNames() {
        List<String> cells = rowCells(ConfigurationReference.renderFacts(E, TEXTS));

        assertEquals("`first` (First)", cells.get(2));
        assertEquals("`first` (First), `second_one` (Second one)", cells.get(3));
    }

    /**
     * Bug: the reference showing an empty default cell or no count; an empty ID given as the example, or "such as" with none
     */
    @Test
    void t484_writesStatColumnsAsAList() {
        List<String> cells = rowCells(ConfigurationReference.renderFacts(ClientSettings.STAT_COLUMNS, KEYS));

        assertEquals("`[\"minecraft.custom:minecraft.play_time\",\"minecraft.custom:minecraft.deaths\",\"\",\"\",\"\",\"\"]`", cells.get(2));
        assertEquals("a list of 6 stat IDs such as `minecraft.custom:minecraft.play_time`, each at most once; an empty ID leaves its column empty", cells.get(3));

        UniqueStatListSetting emptyFirst = new UniqueStatListSetting("statColumns", List.of("", "minecraft.custom:minecraft.deaths"), "v0.5");
        assertEquals("a list of 2 stat IDs such as `minecraft.custom:minecraft.deaths`, each at most once; an empty ID leaves its column empty",
                rowCells(ConfigurationReference.renderFacts(emptyFirst, KEYS)).get(3), "the example skips an empty first column");

        UniqueStatListSetting allEmpty = new UniqueStatListSetting("statColumns", List.of("", ""), "v0.5");
        assertEquals("a list of 2 stat IDs, each at most once; an empty ID leaves its column empty", rowCells(ConfigurationReference.renderFacts(allEmpty, KEYS)).get(3), "no example without a stat");
    }

    /**
     * Bug: a missing text written into the docs as "null s"
     */
    @Test
    void t452_missingTranslationThrows() {
        Function<String, String> withoutUnit = key -> key.equals("scoreline.unit.seconds") ? null : "<" + key + ">";

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, () -> ConfigurationReference.renderFacts(I, withoutUnit));

        assertTrue(thrown.getMessage().contains("scoreline.unit.seconds"), thrown.getMessage());
    }

    /**
     * Bug: a missing text stopping the run at once, so the other problems of the page stay unreported
     */
    @Test
    void t453_missingTranslationIsOneOfThePageProblems() {
        Function<String, String> withoutUnit = key -> key.equals("scoreline.unit.seconds") ? null : "<" + key + ">";
        // Line 1: interval, line 3: oldKey
        String page = block("interval", "") + block("oldKey", "");

        String problems = assertThrows(IllegalArgumentException.class, () -> ConfigurationReference.update(page, listOf(I), withoutUnit)).getMessage();

        assertTrue(problems.contains("line 1: no text for scoreline.unit.seconds"), problems);
        assertTrue(problems.contains("line 3"), problems);
    }

    /**
     * Bug: a | in a name or unit ending the table cell, so the row gets an extra column
     */
    @Test
    void t454_escapesPipesInTexts() {
        Function<String, String> withPipes = key -> key.equals("scoreline.unit.seconds") ? "%s s|t" : "a|b";

        String row = ConfigurationReference.renderFacts(I, withPipes).lines().filter(line -> line.startsWith("|")).toList().get(2);

        assertEquals("| a\\|b | `interval` | 2 s\\|t | 1 s\\|t to 60 s\\|t | v0.4 |", row);
    }

    /**
     * Bug: prose touched or lost, an empty list treated as an error, or a second run changing the page
     */
    @Test
    void t387_fillsBlocksAndKeepsEverythingElse() {
        String page = "# Client configuration\n\nIntro.\n\n## Flag { #flag }\n\n" + block("flag", "old content\n") + "\nProse between.\n\n## Interval { #interval }\n\n" + block("interval", "")
                + "\nThe end.\n";
        String expected = "# Client configuration\n\nIntro.\n\n## Flag { #flag }\n\n" + block("flag", ConfigurationReference.renderFacts(B, KEYS)) + "\nProse between.\n\n## Interval { #interval }\n\n"
                + block("interval", ConfigurationReference.renderFacts(I, KEYS)) + "\nThe end.\n";
        SettingList settings = listOf(B, I);

        String updated = ConfigurationReference.update(page, settings, KEYS);

        assertEquals(expected, updated);
        assertEquals(updated, ConfigurationReference.update(updated, settings, KEYS));

        String withoutBlocks = "# Server configuration\n\nNo settings yet.\n";
        assertEquals(withoutBlocks, ConfigurationReference.update(withoutBlocks, listOf(), KEYS));
    }

    /**
     * Bug: a settings screen link landing nowhere, because the heading above a block lacks the setting's id, carries another setting's, or the id sits on a heading further up
     */
    @Test
    void t554_headingWithoutTheKeysIdThrows() {
        // Blocks open on lines 3, 7 and 12
        String page = "## Flag\n\n" + block("flag", "") + "\n## Interval { #flag }\n" + block("interval", "") + "\n## Stepped { #stepped }\n### Note\n" + block("stepped", "");
        // A block with no heading above it
        String atTheTop = block("flag", "");

        String problems = problems(page, listOf(B, I, S));

        assertTrue(problems.contains("line 3: the heading above the block of `flag` lacks { #flag }"), problems);
        assertTrue(problems.contains("line 7: the heading above the block of `interval` lacks { #interval }"), problems);
        assertTrue(problems.contains("line 12: the heading above the block of `stepped` lacks { #stepped }"), problems);
        assertTrue(problems(atTheTop, listOf(B)).contains("line 1: the heading above the block of `flag` lacks { #flag }"));

        // A comment in a fenced example of the settings file is no heading, with either fence
        for (String fence : List.of("```", "~~~")) {
            String withExample = "## Flag { #flag }\n\n" + fence + "toml\n# flag = false\n" + fence + "\n\n" + block("flag", "");
            assertTrue(ConfigurationReference.update(withExample, listOf(B), KEYS).contains("| `flag` |"), fence);
        }
        // After the fence closes, a heading counts again
        String afterExample = "## Flag { #flag }\n\n```\n# a comment\n```\n## Other\n\n" + block("flag", "");
        assertTrue(problems(afterExample, listOf(B)).contains("lacks { #flag }"));
    }

    /**
     * Bug: a new setting left out of the docs
     */
    @Test
    void t446_settingWithoutBlockThrows() {
        String page = "## Flag\n" + block("flag", "");

        assertTrue(problems(page, listOf(B, I)).contains("interval"));
    }

    /**
     * Bug: a removed setting still documented, a typo in a marker silently ignored, or only the first problem reported
     */
    @Test
    void t447_blockForNoSettingThrows() {
        // Line 1: flag, line 3: oldKey, line 5: an opening line without a key
        String page = block("flag", "") + block("oldKey", "") + "<!-- generated -->\n<!-- /generated -->\n";

        String problems = problems(page, listOf(B));

        assertTrue(problems.contains("oldKey"), problems);
        assertTrue(problems.contains("line 3"), problems);
        assertTrue(problems.contains("line 5"), problems);
    }

    /**
     * Bug: a setting documented twice with one copy left stale
     */
    @Test
    void t448_secondBlockForTheSameSettingThrows() {
        // The second block opens on line 4
        String page = block("flag", "") + "\n" + block("flag", "");

        String problems = problems(page, listOf(B));

        assertTrue(problems.contains("line 4"), problems);
    }

    /**
     * Bug: the rest of the page swallowed as block content and replaced
     */
    @Test
    void t449_brokenMarkersThrow() {
        String unclosed = "Intro.\n<!-- generated flag -->\nProse that must stay.\n";
        assertTrue(problems(unclosed, listOf(B)).contains("line 2"));

        String nested = "<!-- generated flag -->\n<!-- generated interval -->\n<!-- /generated -->\n";
        assertTrue(problems(nested, listOf(B, I)).contains("line 2"));

        String closingOnly = block("flag", "") + "Prose.\n<!-- /generated -->\n";
        assertTrue(problems(closingOnly, listOf(B)).contains("line 4"));
    }

    /**
     * Bug: the page's order drifting from the file's and the screen's
     */
    @Test
    void t450_blocksOutOfDefinitionOrderThrow() {
        String page = block("interval", "") + block("flag", "");

        assertThrows(IllegalArgumentException.class, () -> ConfigurationReference.update(page, listOf(B, I), KEYS));
    }

    /**
     * Bug: a client setting documented on the server page, or the reverse
     */
    @Test
    void t451_settingOfTheOtherFileThrows() {
        String page = block("flag", "") + block("interval", "");

        assertTrue(problems(page, listOf(I)).contains("flag"));
    }

    /**
     * Bug: the pages out of date with the code (spec: the build fails); a setting class that imports Minecraft (NoClassDefFoundError)
     */
    @Test
    void t388_pagesAreUpToDate() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(Path.of(System.getProperty("scoreline.langFile")))).getAsJsonObject();
        Function<String, String> english = key -> lang.has(key) ? lang.get(key).getAsString() : null;

        assertUpToDate(System.getProperty("scoreline.clientConfigReference"), ClientSettings.ALL, english);
        assertUpToDate(System.getProperty("scoreline.serverConfigReference"), ServerSettings.ALL, english);
    }

    private static void assertUpToDate(String pagePath, SettingList settings, Function<String, String> translate) throws IOException {
        String page = Files.readString(Path.of(pagePath));
        String updated;
        try {
            updated = ConfigurationReference.update(page, settings, translate);
        }
        catch (IllegalArgumentException e) {
            fail(pagePath + " has problems; fix them, then run " + COMMAND + ":\n" + e.getMessage());
            return;
        }
        assertEquals(page, updated, pagePath + " is out of date; run " + COMMAND);
    }
}
