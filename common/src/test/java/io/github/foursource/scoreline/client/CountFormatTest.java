package io.github.foursource.scoreline.client;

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
}
