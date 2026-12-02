package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class HealthBlinkTest {
    /**
     * Bug: the old value not held for 20 ticks
     */
    @Test
    void t265_displayedValueFollows20TicksLate() {
        HealthBlink blink = new HealthBlink(20);
        blink.update(14, 100);
        assertEquals(20, blink.displayedValue(), "at tick 100");
        blink.update(14, 120);
        assertEquals(20, blink.displayedValue(), "at tick 120");
        blink.update(14, 121);
        assertEquals(14, blink.displayedValue(), "at tick 121");
    }

    /**
     * Bug: drop and rise use the same duration, or the 3-tick phase is wrong or off by one
     */
    @Test
    void t266_blinksLongerAfterDropThanAfterRise() {
        HealthBlink blink = new HealthBlink(20);
        blink.update(14, 100);
        assertAll(() -> assertFalse(blink.isBlinking(100), "drop, tick 100"), () -> assertTrue(blink.isBlinking(103), "drop, tick 103"),
                () -> assertTrue(blink.isBlinking(105), "drop, tick 105: 15 ticks left, 15 % 6 = 3"));
        blink.update(20, 200);
        assertAll(() -> assertTrue(blink.isBlinking(205), "rise, tick 205"), () -> assertFalse(blink.isBlinking(210), "rise, tick 210"));
    }

    /**
     * Bug: blinking restarted without a change
     */
    @Test
    void t267_sameValueNeverBlinks() {
        HealthBlink blink = new HealthBlink(20);
        for (long tick = 0; tick <= 100; tick++) {
            blink.update(20, tick);
            assertFalse(blink.isBlinking(tick), "tick " + tick);
        }
    }
}
