package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.stats.StatFormatter;

public class TimeFormatTest {
    /** Ticks per second. */
    private static final long T = 20;
    private static final long MINUTE = 60;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;
    private static final long YEAR = 365 * DAY;

    private static String labeled(long ticks) {
        return TimeFormat.LABELED.format(ticks);
    }

    private static String digital(long ticks) {
        return TimeFormat.DIGITAL.format(ticks);
    }

    /**
     * Bug: a strict {@code > 0.5} threshold written as {@code >=}, or a unit off by one step; a negative value below one second clamped to 0. Larger negative values differ from vanilla on purpose,
     * which writes them in seconds (T-560)
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = { -600, -20, -19, -1, 0, 1, 19, 20, 600, 601, 36000, 36001, 864000, 864001, 315360000, 315360001, Integer.MAX_VALUE })
    void t227_decimalMatchesVanilla(int value) {
        assertEquals(StatFormatter.TIME.format(value), TimeFormat.DECIMAL.format(value));
    }

    /**
     * Bug: long cast to int before formatting, which turns it negative
     */
    @Test
    void t228_decimalBeyondIntRange() {
        assertEquals("6.34 y", TimeFormat.DECIMAL.format(4_000_000_000L));
        assertTrue(TimeFormat.DECIMAL.format(Long.MAX_VALUE).endsWith(" y"));
    }

    /**
     * Bug: seconds rounded instead of cut, a missing leading zero or one before 10, or minutes taken modulo 100
     */
    @Test
    void t374_labeledBelowADay() {
        assertAll(() -> assertEquals("00 h 00 m 00 s", labeled(0)), () -> assertEquals("00 h 00 m 00 s", labeled(19)), () -> assertEquals("01 h 30 m 00 s", labeled((1 * HOUR + 30 * MINUTE) * T)),
                () -> assertEquals("10 h 10 m 10 s", labeled((10 * HOUR + 10 * MINUTE + 10) * T)), () -> assertEquals("23 h 59 m 59 s", labeled((DAY - 1) * T)));
    }

    /**
     * Bug: an off-by-one at the day or year boundary, or days not taken modulo 365
     */
    @Test
    void t375_labeledDaysAndYears() {
        assertAll(() -> assertEquals("1 d 00 h", labeled(DAY * T)), () -> assertEquals("364 d 23 h", labeled((364 * DAY + 23 * HOUR) * T)), () -> assertEquals("1 y 0 d", labeled(YEAR * T)),
                () -> assertEquals("2 y 147 d", labeled((2 * YEAR + 147 * DAY) * T)));
    }

    /**
     * Bug: an int cast cutting large values
     */
    @Test
    void t376_labeledLargestValue() {
        // (2^63 - 1) / 20 seconds
        assertEquals("14,623,560,433 y 320 d", labeled(Long.MAX_VALUE));
    }

    /**
     * Bug: a negative value written as "-1 h -30 m …" or "00 h 00 m 00 s", a minus on zero seconds, or Long.MIN_VALUE negated before dividing (it stays negative)
     */
    @Test
    void t404_labeledNegative() {
        assertAll(() -> assertEquals("-01 h 30 m 00 s", labeled(-(5400 * T))), () -> assertEquals("-1 d 00 h", labeled(-(DAY * T))), () -> assertEquals("00 h 00 m 00 s", labeled(-19)),
                () -> assertEquals("-00 h 00 m 01 s", labeled(-20)), () -> assertEquals("-14,623,560,433 y 320 d", labeled(Long.MIN_VALUE)));
    }

    /**
     * Bug: the hours taken modulo 24, a missing leading zero, hours not grouped, or the negative cases written differently from LABELED
     */
    @Test
    void t378_digital() {
        assertAll(() -> assertEquals("00:00:00", digital(0)), () -> assertEquals("00:00:00", digital(19)), () -> assertEquals("01:30:00", digital(5400 * T)),
                () -> assertEquals("10:10:10", digital((10 * HOUR + 10 * MINUTE + 10) * T)), () -> assertEquals("23:59:59", digital((DAY - 1) * T)), () -> assertEquals("24:00:00", digital(DAY * T)),
                () -> assertEquals("8,759:59:59", digital((364 * DAY + DAY - 1) * T)), () -> assertEquals("8,760:00:00", digital(YEAR * T)),
                () -> assertEquals("128,102,389,400,760:46:30", digital(Long.MAX_VALUE)), () -> assertEquals("00:00:00", digital(-19)), () -> assertEquals("-00:00:01", digital(-20)),
                () -> assertEquals("-128,102,389,400,760:46:30", digital(Long.MIN_VALUE)));
    }

    /**
     * Bug: every negative time written in seconds (v0.4: -1.5 h as "-5400.0 s"); the fraction, or the minus of a time below one second, lost by taking whole seconds; a minus before zero; overflow
     * when negating the smallest value
     */
    @Test
    void t560_decimalNegative() {
        String smallest = TimeFormat.DECIMAL.format(Long.MIN_VALUE);
        assertAll(() -> assertEquals("-1.50 h", TimeFormat.DECIMAL.format(-108_000)), () -> assertEquals("-0.05 s", TimeFormat.DECIMAL.format(-1)),
                () -> assertEquals("-0.95 s", TimeFormat.DECIMAL.format(-19)), () -> assertEquals("-1.00 min", TimeFormat.DECIMAL.format(-1_200)),
                () -> assertEquals("0.0 s", TimeFormat.DECIMAL.format(0)), () -> assertTrue(smallest.startsWith("-") && smallest.endsWith(" y"), smallest));
    }
}
