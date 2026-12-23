package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

public class DecimalsFormatTest {
    /**
     * Bug: the sign lost below one; digits lost in a {@code double}; overflow at {@code Long.MIN_VALUE}; the whole part not grouped
     */
    @Test
    void t706_twoPlacesExactForEveryLong() {
        DecimalsFormat twoPlaces = new DecimalsFormat(2);

        assertAll(() -> assertEquals("0.00", twoPlaces.format(0), "0"), () -> assertEquals("0.05", twoPlaces.format(5), "5"), () -> assertEquals("-0.05", twoPlaces.format(-5), "-5"),
                () -> assertEquals("1,234.56", twoPlaces.format(123_456), "123,456"), () -> assertEquals("92,233,720,368,547,758.07", twoPlaces.format(Long.MAX_VALUE), "Long.MAX_VALUE"),
                () -> assertEquals("-92,233,720,368,547,758.08", twoPlaces.format(Long.MIN_VALUE), "Long.MIN_VALUE"));
    }

    /**
     * Bug: the decimals padded to a fixed number of digits, or the fewest or most places off by one
     */
    @Test
    void t706_decimalsPaddedToThePlaces() {
        assertAll(() -> assertEquals("0.1", new DecimalsFormat(1).format(1), "one place"), () -> assertEquals("0.000000001", new DecimalsFormat(9).format(1), "nine places"));
    }

    /**
     * Bug: a limit of the places missing or off by one, so a wrong number of places fails only while the TAB list is drawn
     */
    @Test
    void t706_placesOutsideOneToNineRejected() {
        assertAll(() -> assertThrows(IllegalArgumentException.class, () -> new DecimalsFormat(0), "no places"),
                () -> assertThrows(IllegalArgumentException.class, () -> new DecimalsFormat(10), "ten places"));
    }
}
