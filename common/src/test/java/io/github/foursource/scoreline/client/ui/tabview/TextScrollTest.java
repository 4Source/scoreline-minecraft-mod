package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class TextScrollTest {
    /** The hold at the start and at the end, written out so a changed constant fails the tests. */
    private static final long H = 1_500;

    /**
     * Bug: short headers move
     */
    @ParameterizedTest(name = "overflow {0} at {1} ms")
    @CsvSource({ "0, 0", "0, 2500", "0, 3500", "0, 5500", "-5, 0", "-5, 2500", "-5, 3500", "-5, 5500" })
    void t261_noOverflowNeverMoves(int overflow, long nowMillis) {
        assertEquals(0, new TextScroll(50, nowMillis).offset(overflow));
    }

    /**
     * Bug: no hold at the start, or wrong speed
     */
    @Test
    void t262_holdsAtStartThenMovesAt25PixelsPerSecond() {
        assertAll(() -> assertEquals(0, new TextScroll(50, 0).offset(50)), () -> assertEquals(0, new TextScroll(50, H).offset(50)), () -> assertEquals(25, new TextScroll(50, H + 1000).offset(50)),
                () -> assertEquals(50, new TextScroll(50, H + 2000).offset(50)));
    }

    /**
     * Bug: no hold at the end, or no way back
     */
    @Test
    void t263_holdsAtEndThenMovesBack() {
        assertEquals(50 - 25, new TextScroll(50, H + 2000 + H + 1000).offset(50));
    }

    /**
     * Bug: headers out of step, or a shorter text moving past its end
     */
    @Test
    void t264_shorterAndLongerTextStayInStep() {
        TextScroll moving = new TextScroll(50, H + 1500);
        TextScroll atEnd = new TextScroll(50, H + 2000);
        TextScroll atCycleEnd = new TextScroll(50, 2 * (H + 2000));
        assertAll(() -> assertEquals(25, moving.offset(25)), () -> assertEquals(37, moving.offset(50)), () -> assertEquals(25, atEnd.offset(25)), () -> assertEquals(50, atEnd.offset(50)),
                () -> assertEquals(0, atCycleEnd.offset(25)), () -> assertEquals(0, atCycleEnd.offset(50)));
    }

    /**
     * Bug: a too-small maximum lets the text stop before its end, or shortens the cycle so the way back is cut off
     */
    @Test
    void t279_tooSmallMaximumCountsAsOverflow() {
        assertAll(() -> assertEquals(50, new TextScroll(10, H + 2000).offset(50)), () -> assertEquals(25, new TextScroll(10, 2 * H + 2000 + 1000).offset(50)));
    }

    /**
     * Bug: the way back rounds up, because the subtraction is rounded instead of the result
     */
    @Test
    void t295_wayBackRoundsDown() {
        // 20 ms into the way back the text has moved 0.5 px: 49.5, rounded down
        assertEquals(49, new TextScroll(50, 2 * H + 2000 + 20).offset(50));
    }

    /**
     * Bug: a negative time stops the scrolling, because {@code %} gives a negative phase
     */
    @Test
    void t296_negativeTimeScrollsLikePositive() {
        // one cycle (7000 ms) before H + 1000
        assertEquals(25, new TextScroll(50, H + 1000 - 7000).offset(50));
    }
}
