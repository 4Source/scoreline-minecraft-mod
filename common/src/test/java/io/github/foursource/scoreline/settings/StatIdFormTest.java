package io.github.foursource.scoreline.settings;

import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;

import static org.junit.jupiter.api.Assertions.*;

/** The forms of a stat ID, each checked against the pattern that defines it. */
public class StatIdFormTest {
    /** {@code <namespace>(.<path>)?:<namespace>.<path>}, the parts from Minecraft's resource location characters, a path also with {@code /}. */
    private static final Pattern MINECRAFT_FORM = Pattern.compile("[a-z0-9_.-]+(\\.[a-z0-9_./-]+)?:[a-z0-9_.-]+\\.[a-z0-9_./-]+");
    /** {@link #MINECRAFT_FORM}, or {@code <namespace>:<path>}, a general API stat's. */
    private static final Pattern FORM = Pattern.compile(MINECRAFT_FORM + "|[a-z0-9_.-]+:[a-z0-9_./-]+");
    /** One letter and every character with a meaning of its own in the form. */
    private static final String STRUCTURE = "a:./";
    private static final int LONGEST_STRUCTURE = 8;
    /** Beyond ASCII, so letters such as "\u00e4" are tried too. */
    private static final char CHARACTERS = 0x250;

    /**
     * Bug: an ID accepted that makes ObjectiveCriteria.byName throw on the server thread, or a mod's stat refused
     */
    @Test
    void t588_minecraftStatIdHasTheForm() {
        checkForm(MINECRAFT_FORM, UniqueStatListSetting::isMinecraftStatId);

        String longest = "a.b/c:d." + "e".repeat(Protocol.MAX_STAT_ID_LENGTH - 8);
        assertTrue(UniqueStatListSetting.isMinecraftStatId(longest));
        assertFalse(UniqueStatListSetting.isMinecraftStatId(longest + "e"));
    }

    /**
     * Bug: a general API stat refused in the config file, or any other text accepted there
     */
    @Test
    void t680_statIdHasOneOfTheTwoForms() {
        checkForm(FORM, UniqueStatListSetting::isValidStatId);

        for (String start : List.of("a:b.", "a:", "a:b/")) {
            String longest = start + "c".repeat(Protocol.MAX_STAT_ID_LENGTH - start.length());
            assertTrue(UniqueStatListSetting.isValidStatId(longest), longest);
            assertFalse(UniqueStatListSetting.isValidStatId(longest + "c"), longest + "c");
        }
    }

    /**
     * Compares a check with its pattern for every short text of {@link #STRUCTURE}'s characters, and for every character below {@link #CHARACTERS} in each place of an ID.
     *
     * @param form the pattern
     * @param check the check
     */
    private static void checkForm(Pattern form, Predicate<String> check) {
        checkEveryStructure("", form, check);
        // Where the character stands: alone or last in each part of a Minecraft stat's ID, with and without a path in its type, and of a general API stat's
        List<String> places = List.of("%s:b.c", "a%s:b.c", "a.%s:b.c", "a.b%s:b.c", "a:%s.c", "a:b%s.c", "a:b.%s", "a:b.c%s", "%s:b", "a%s:b", "a:%s", "a:b%s");
        for (char c = 0; c < CHARACTERS; c++) {
            for (String place : places) {
                checkId(place.replace("%s", String.valueOf(c)), form, check);
            }
        }
    }

    /**
     * Checks every text of {@link #STRUCTURE}'s characters that starts with a prefix and has at most {@link #LONGEST_STRUCTURE}.
     *
     * @param prefix the start of the texts
     * @param form the pattern
     * @param check the check
     */
    private static void checkEveryStructure(String prefix, Pattern form, Predicate<String> check) {
        checkId(prefix, form, check);
        if (prefix.length() < LONGEST_STRUCTURE) {
            for (char c : STRUCTURE.toCharArray()) {
                checkEveryStructure(prefix + c, form, check);
            }
        }
    }

    /**
     * Checks that a text is accepted exactly when the pattern matches it.
     *
     * @param id a text of at most {@link Protocol#MAX_STAT_ID_LENGTH} characters
     * @param form the pattern
     * @param check the check
     */
    private static void checkId(String id, Pattern form, Predicate<String> check) {
        assertEquals(form.matcher(id).matches(), check.test(id), id);
    }
}
