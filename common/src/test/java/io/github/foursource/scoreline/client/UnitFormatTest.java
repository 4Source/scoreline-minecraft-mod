package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.foursource.scoreline.net.wire.StatText;

public class UnitFormatTest {
    private static final String KEY = "examplemod.unit.coins";
    private static final StatText UNIT = new StatText(KEY, null);

    /** The language file: the unit's text by its key. A key without a text is given back itself, as the game does. */
    private final Map<String, String> language = new HashMap<>();

    /**
     * Makes a whole number's format with the unit {@link #UNIT}, translated by {@link #language}.
     *
     * @return the format
     */
    private UnitFormat wholeNumberWithUnit() {
        return new UnitFormat(CountFormat.GROUPED, UNIT, text -> language.getOrDefault(text.key(), text.key()));
    }

    /**
     * Bug: the unit on the wrong side; the sign moved in front of the unit; a value hidden by a translation without its place
     *
     * @param text the unit's text in the language file
     * @param value the value to write
     * @param expected the text the column shows
     */
    @ParameterizedTest
    @CsvSource({ "%s coins, 1234, '1,234 coins'", "$%s, 1234, '$1,234'", "$%s, -3, $-3", "coins, 1234, '1,234'" })
    void t708_unitStandsWhereItsTextSays(String text, long value, String expected) {
        language.put(KEY, text);

        assertEquals(expected, wholeNumberWithUnit().format(value));
    }

    /**
     * Bug: the key shown in place of the value when the unit has no text at all
     */
    @Test
    void t708_unitWithoutATextGivesTheNumberAlone() {
        assertEquals("1,234", wholeNumberWithUnit().format(1234));
    }

    /**
     * Bug: a number with decimal places written as a whole one
     */
    @Test
    void t708_numberIsWrittenByItsOwnFormat() {
        assertEquals("12.50 coins", new UnitFormat(new DecimalsFormat(2), UNIT, text -> "%s coins").format(1250));
    }

    /**
     * Bug: a unit in the old language until the game restarts
     */
    @Test
    void t708_unitFollowsTheLanguage() {
        UnitFormat format = wholeNumberWithUnit();
        language.put(KEY, "%s coins");
        assertEquals("1,234 coins", format.format(1234));

        language.put(KEY, "%s Münzen");
        assertEquals("1,234 Münzen", format.format(1234));
    }
}
