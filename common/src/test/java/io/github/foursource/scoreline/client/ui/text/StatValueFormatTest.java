package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.stats.StatFormatter;

public class StatValueFormatTest {
    /**
     * Bug: grouping or locale differs from vanilla
     */
    @Test
    void t226_countMatchesVanilla() {
        assertEquals(StatFormatter.DEFAULT.format(1234567), StatValueFormat.COUNT.format(1234567));
    }

    /**
     * Bug: a strict {@code > 0.5} threshold written as {@code >=}, or a unit off by one step; a negative value clamped to 0, or its size compared with {@code Math.abs} (which also overflows at
     * {@code Integer.MIN_VALUE})
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = { Integer.MIN_VALUE, -1, 0, 19, 20, 600, 601, 36000, 36001, 864000, 864001, 315360000, 315360001, Integer.MAX_VALUE })
    void t227_timeMatchesVanilla(int value) {
        assertEquals(StatFormatter.TIME.format(value), StatValueFormat.TIME.format(value));
    }

    /**
     * Bug: long cast to int before formatting, which turns it negative
     */
    @Test
    void t228_timeBeyondIntRange() {
        assertEquals("6.34 y", StatValueFormat.TIME.format(4_000_000_000L));
        assertTrue(StatValueFormat.TIME.format(Long.MAX_VALUE).endsWith(" y"));
    }

    /**
     * Bug: overflow or lost sign in grouping
     */
    @Test
    void t229_countBeyondIntRangeAndNegative() {
        assertEquals("9,223,372,036,854,775,807", StatValueFormat.COUNT.format(Long.MAX_VALUE));
        assertEquals("-5", StatValueFormat.COUNT.format(-5));
    }
}
