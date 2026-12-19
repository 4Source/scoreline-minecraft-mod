package io.github.foursource.scoreline.net.wire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

public class UnitTextTest {
    /**
     * Bug: the unit on the wrong side of the number; a percent sign shown twice or taken for the number's place
     *
     * @param text the unit's text
     * @param expected the number 5 with the unit
     */
    @ParameterizedTest
    @CsvSource({ "%s coins, 5 coins", "$%s, $5", "%s, 5", "%s%%, 5%", "%%%s, %5", "about %s g, about 5 g" })
    void t734_unitStandsAroundTheNumber(String text, String expected) {
        assertEquals(Optional.of(expected), UnitText.parse(text).map(unit -> unit.around("5")));
    }

    /**
     * Bug: the two sides swapped in the record
     */
    @Test
    void t734_knowsWhatStandsOnEachSide() {
        assertEquals(Optional.of(new UnitText("about ", " g")), UnitText.parse("about %s g"));
    }

    /**
     * Bug: a text without the number shown, or with the number twice; a format Java knows but the unit does not
     *
     * @param text the unit's text
     */
    @ParameterizedTest
    @ValueSource(strings = { "%%s", "coins", "", "%s %s", "%1$s", "%d", "5% %s", "%s %" })
    void t734_unusableTextsAreRefused(String text) {
        assertEquals(Optional.empty(), UnitText.parse(text));
    }
}
