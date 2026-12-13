package io.github.foursource.scoreline.settings;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;

import static org.junit.jupiter.api.Assertions.*;

/** The form of a stat ID, checked against the pattern that defines it. */
public class StatIdFormTest {
    /** {@code <type>:<namespace>.<path>}, each part from Minecraft's resource location characters, the path also with {@code /}. */
    private static final Pattern FORM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_.-]+\\.[a-z0-9_./-]+");
    /** One letter and every character with a meaning of its own in the form. */
    private static final String STRUCTURE = "a:./";
    private static final int LONGEST_STRUCTURE = 8;
    /** Beyond ASCII, so letters such as "\u00e4" are tried too. */
    private static final char CHARACTERS = 0x250;

    /**
     * Bug: an ID accepted that makes ObjectiveCriteria.byName throw on the server thread, or a mod's stat refused
     */
    @Test
    void t588_statIdHasTheForm() {
        assertFalse(UniqueStatListSetting.isValidStatId(""));
        checkEveryStructure("");
        for (char c = 0; c < CHARACTERS; c++) {
            checkForm(c + ":b.c");
            checkForm("a" + c + ":b.c");
            checkForm("a:" + c + ".c");
            checkForm("a:b" + c + ".c");
            checkForm("a:b." + c);
            checkForm("a:b.c" + c);
        }

        String longest = "a:b." + "c".repeat(Protocol.MAX_STAT_ID_LENGTH - 4);
        assertTrue(UniqueStatListSetting.isValidStatId(longest));
        assertFalse(UniqueStatListSetting.isValidStatId(longest + "c"));
    }

    /**
     * Checks every text of {@link #STRUCTURE}'s characters that starts with a prefix and has at most {@link #LONGEST_STRUCTURE}.
     *
     * @param prefix the start of the texts
     */
    private static void checkEveryStructure(String prefix) {
        checkForm(prefix);
        if (prefix.length() < LONGEST_STRUCTURE) {
            for (char c : STRUCTURE.toCharArray()) {
                checkEveryStructure(prefix + c);
            }
        }
    }

    /**
     * Checks that an ID is valid exactly when the pattern matches it.
     *
     * @param id an ID of at most {@link Protocol#MAX_STAT_ID_LENGTH} characters
     */
    private static void checkForm(String id) {
        assertEquals(FORM.matcher(id).matches(), UniqueStatListSetting.isValidStatId(id), id);
    }
}
