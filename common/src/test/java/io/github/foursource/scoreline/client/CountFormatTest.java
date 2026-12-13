package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import net.minecraft.stats.StatFormatter;

public class CountFormatTest {
    /**
     * Bug: grouping or locale differs from vanilla
     */
    @Test
    void t226_groupedMatchesVanilla() {
        assertEquals(StatFormatter.DEFAULT.format(1234567), CountFormat.GROUPED.format(1234567));
    }

    /**
     * Bug: overflow or lost sign in grouping
     */
    @Test
    void t229_groupedBeyondIntRangeAndNegative() {
        assertEquals("9,223,372,036,854,775,807", CountFormat.GROUPED.format(Long.MAX_VALUE));
        assertEquals("-5", CountFormat.GROUPED.format(-5));
    }

    /**
     * Bug: a {@code double} losing digits; the minus lost below one; overflow at {@code Long.MIN_VALUE}
     */
    @Test
    void t494_tenthsExactForEveryLong() {
        assertAll(() -> assertEquals("0.00", CountFormat.TENTHS.format(0), "0"), () -> assertEquals("0.70", CountFormat.TENTHS.format(7), "7"),
                () -> assertEquals("-0.70", CountFormat.TENTHS.format(-7), "-7"), () -> assertEquals("1234.50", CountFormat.TENTHS.format(12_345), "12,345"),
                () -> assertEquals("922337203685477580.70", CountFormat.TENTHS.format(Long.MAX_VALUE), "Long.MAX_VALUE"),
                () -> assertEquals("-922337203685477580.80", CountFormat.TENTHS.format(Long.MIN_VALUE), "Long.MIN_VALUE"),
                // Written out above; vanilla's own answer where a double is still exact, so a changed vanilla shows here
                () -> assertEquals(StatFormatter.DIVIDE_BY_TEN.format(12_345), CountFormat.TENTHS.format(12_345), "vanilla for 12,345"));
    }
}
