package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.stats.StatFormatter;

public class DistanceFormatTest {
    /** The default locale before the test, restored after it. */
    private Locale defaultLocale;

    /** A German game: a format that follows the default locale writes {@code ,} as the decimal mark. */
    @BeforeEach
    void useGermanLocale() {
        defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
    }

    /** Restores the locale, so later tests see the JVM's own. */
    @AfterEach
    void restoreLocale() {
        Locale.setDefault(defaultLocale);
    }

    /**
     * Bug: the boundaries at half a metre and half a kilometre off by one; {@code 1.9 m} or {@code 1.010 m} from the padding; a half rounded down; {@code ,} as decimal mark in a German game
     */
    @Test
    void t492_unitsAndBoundariesAsVanilla() {
        assertAll(() -> assertEquals("0 cm", metric(0), "0"), () -> assertEquals("50 cm", metric(50), "50"), () -> assertEquals("0.51 m", metric(51), "51"),
                () -> assertEquals("500.00 m", metric(50_000), "50,000"), () -> assertEquals("0.50 km", metric(50_001), "50,001"), () -> assertEquals("1234.57 km", metric(123_456_789), "123,456,789"),
                () -> assertEquals("1.09 m", metric(109), "109"), () -> assertEquals("1.10 m", metric(110), "110"), () -> assertEquals("0.60 km", metric(60_499), "60,499"),
                () -> assertEquals("0.61 km", metric(60_500), "60,500"));
        // Written out above; vanilla's own answer for the same values, so a changed vanilla shows here. Not 60,500: vanilla rounds the double, which lies just below the half
        for (int cm : new int[] { 0, 50, 51, 109, 110, 50_000, 50_001, 60_499, 123_456_789 }) {
            assertEquals(StatFormatter.DISTANCE.format(cm), metric(cm), "vanilla for " + cm);
        }
    }

    /**
     * Bug: a negative API value written as centimeters; precision lost on the largest value; {@code Math.abs} overflowing at {@code Long.MIN_VALUE}
     */
    @Test
    void t493_negativeAndLargestValues() {
        assertAll(() -> assertEquals("-0.51 m", metric(-51), "-51"), () -> assertEquals("-1234.57 km", metric(-123_456_789), "-123,456,789"),
                () -> assertEquals("92233720368547.76 km", metric(Long.MAX_VALUE), "Long.MAX_VALUE"), () -> assertEquals("-92233720368547.76 km", metric(Long.MIN_VALUE), "Long.MIN_VALUE"));
    }

    /**
     * Writes a distance with {@link DistanceFormat#METRIC}.
     *
     * @param cm the distance in centimetres
     * @return the text the column shows
     */
    private static String metric(long cm) {
        return DistanceFormat.METRIC.format(cm);
    }
}
