package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.settings.Setting.IntegerSetting;

/**
 * The mapping between a whole-number setting and a slider's position, and the arrow keys' steps.
 */
public class SliderPositionTest {
    /** The refresh interval's shape: 50 to 60,000 in steps of 50. */
    private static final IntegerSetting WIDE = new IntegerSetting("wide", 1000, 50, 60000, 50, null, "v0.5");

    /** A short range in steps of 1, where every value has its own slider position. */
    private static final IntegerSetting SHORT = new IntegerSetting("short", 5, 1, 20, 1, null, "v0.5");

    /** Every int, whose max - min does not fit an int. */
    private static final IntegerSetting WIDEST = new IntegerSetting("widest", 0, Integer.MIN_VALUE, Integer.MAX_VALUE, 1, null, "v0.5");

    /**
     * Bug: the slider's ends off by one step; a value between steps
     */
    @Test
    void t472_endsAndStepsOfAWideRange() {
        assertEquals(0.0, SliderPosition.fractionOf(WIDE, 50));
        assertEquals(1.0, SliderPosition.fractionOf(WIDE, 60000));
        assertEquals(50, SliderPosition.valueAt(WIDE, 0.0));
        assertEquals(60000, SliderPosition.valueAt(WIDE, 1.0));
        // 50 + round(0.25 × 59,950) = 50 + 14,988 = 15,038, which lies between steps and rounds to 15,050
        assertEquals(15050, SliderPosition.valueAt(WIDE, 0.25));
        assertEquals(WIDE.normalize(50 + (int) Math.round(0.25 * 59950)), SliderPosition.valueAt(WIDE, 0.25));
        assertEquals(50, SliderPosition.valueAt(WIDE, -0.1));
        assertEquals(60000, SliderPosition.valueAt(WIDE, 1.2));
    }

    /**
     * Bug: a slider moved by arrow keys jumping past a value
     */
    @Test
    void t473_everyValueSurvivesTheRoundTrip() {
        for (int value = SHORT.min(); value <= SHORT.max(); value++) {
            assertEquals(value, SliderPosition.valueAt(SHORT, SliderPosition.fractionOf(SHORT, value)), "value " + value);
        }
    }

    /**
     * Bug: an int sum wrapping around, so the slider's end jumps to the other end
     */
    @Test
    void t537_widestRangeDoesNotWrapAround() {
        assertEquals(0.0, SliderPosition.fractionOf(WIDEST, Integer.MIN_VALUE));
        assertEquals(1.0, SliderPosition.fractionOf(WIDEST, Integer.MAX_VALUE));
        assertEquals(Integer.MIN_VALUE, SliderPosition.valueAt(WIDEST, 0.0));
        assertEquals(Integer.MAX_VALUE, SliderPosition.valueAt(WIDEST, 1.0));
        assertEquals(Integer.MAX_VALUE, SliderPosition.valueAt(WIDEST, 1.2));
        assertEquals(Integer.MIN_VALUE, SliderPosition.valueAt(WIDEST, -0.2));
        assertEquals(Integer.MAX_VALUE, SliderPosition.stepped(WIDEST, Integer.MAX_VALUE, 1));
        assertEquals(Integer.MIN_VALUE, SliderPosition.stepped(WIDEST, Integer.MIN_VALUE, -1));
    }

    /**
     * Bug: a dragged handle resting between steps, so it and its text disagree
     */
    @Test
    void t540_snappedRestsOnTheNearestStep() {
        assertEquals(SliderPosition.fractionOf(WIDE, 15050), SliderPosition.snapped(WIDE, 0.25));
        assertEquals(0.0, SliderPosition.snapped(WIDE, 0.0));
        assertEquals(1.0, SliderPosition.snapped(WIDE, 1.0));
    }

    /**
     * Bug: an arrow key skipping steps, or leaving the range at an end
     */
    @Test
    void t533_steppedMovesOneStepAndStopsAtTheEnds() {
        assertEquals(1050, SliderPosition.stepped(WIDE, 1000, 1));
        assertEquals(950, SliderPosition.stepped(WIDE, 1000, -1));
        assertEquals(60000, SliderPosition.stepped(WIDE, 60000, 1));
        assertEquals(50, SliderPosition.stepped(WIDE, 50, -1));
    }
}
