package io.github.foursource.scoreline.tools.perf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

public class PointValueTest {
    private static final double EXACT = 1e-9;

    private static Measurement.Side side(double timeNanos, double memoryBytes, String code) {
        return new Measurement.Side(timeNanos, memoryBytes, code);
    }

    private static Measurement step(Measurement.Side baseline, Measurement.Side current) {
        return new Measurement(null, baseline, current);
    }

    // T-621: the measured time is used, so another machine looks like a change
    @Test
    public void t621_theTimeFollowsTheRatio() {
        PointValue value = PointValue.first(side(100, 0, "A")).next(step(side(200, 0, "A"), side(300, 0, "A")), false);
        assertEquals(100.0 * 300 / 200, value.time(), EXACT);
        assertEquals(100.0 * 300 / 200, value.steadyTime(), EXACT);
        assertEquals(300, value.measuredTime());
    }

    // T-622: the jump counts in the percentage; the line hides it
    // T-623: the steady line starts again at the jump
    @Test
    public void t622_t623_theSteadyTimeLeavesOutAJump() {
        PointValue jump = PointValue.first(side(100, 0, "A")).next(step(side(200, 0, "A"), side(300, 0, "B")), true);
        assertEquals(100.0 * 300 / 200, jump.time(), EXACT);
        assertEquals(100, jump.steadyTime(), EXACT);
        assertEquals("B", jump.timeCode());
        assertEquals("B", jump.code());

        PointValue after = jump.next(step(side(300, 0, "B"), side(330, 0, "B")), false);
        assertEquals(150.0 * 330 / 300, after.time(), EXACT);
        assertEquals(100.0 * 330 / 300, after.steadyTime(), EXACT);
        assertEquals("B", after.timeCode());
    }

    // T-624: the benchmark's new size counts as the mod's
    @Test
    public void t624_aFairChangeKeepsTheTimesScale() {
        PointValue value = PointValue.first(side(100, 1000, "A")).next(step(side(200, 5000, "B"), side(220, 5500, "B")), false);
        assertEquals("A", value.timeCode());
        assertEquals("B", value.code());
        assertEquals(100 * 1.1, value.time(), EXACT);
        assertEquals(5500, value.memory());
        assertEquals(1000.0 * 5500 / 5000, value.steadyMemory(), EXACT);
    }

    // T-625: small differences add up, and the percentages with and without changes disagree
    @Test
    public void t625_memoryContinuesFromThePoint() {
        PointValue value = PointValue.first(side(100, 1000, "A")).next(step(side(1, 1010, "A"), side(1, 1100, "A")), false);
        assertEquals(1100, value.steadyMemory(), EXACT);
        assertEquals(1100, value.memory());
    }

    // T-626: division by almost 0; the steady line sticks at 0 for good
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = { "0.4, -, 48, -, 48", "1, -, 48, -, 48", "48, -, 0, 48, 48", "0, 5000, 10000, -, 5000", "100, 0, 48, 0, 100", "100, 1, 2, -, 200", "0.4, -, 0, -, 0",
            "0.5, 10, 2, -, 0" })
    public void t626_memoryAroundZeroUsesTheDifference(double start, Double jump, double second, Double third, double steady) {
        PointValue value = PointValue.first(side(1, start, "A"));
        String code = "A";
        if (jump != null) {
            value = value.next(step(side(1, start, "A"), side(1, jump, "B")), true);
            assertEquals(start, value.steadyMemory());
            code = "B";
        }
        value = value.next(step(side(1, value.memory(), code), side(1, second, code)), false);
        if (third != null) {
            value = value.next(step(side(1, second, code), side(1, third, code)), false);
        }
        assertEquals(steady, value.steadyMemory(), EXACT);
    }

    // T-655: +200 % on a connected line, although nothing changed
    @Test
    public void t655_aJumpAfterAFairChangeHasAScaleOfItsOwn() {
        PointValue first = PointValue.first(side(100, 0, "A"));
        PointValue nightly = first.next(step(side(300, 0, "B"), side(300, 0, "B")), false).next(step(side(300, 0, "B"), side(300, 0, "C")), true);
        PointValue release = first.next(step(side(100, 0, "A"), side(300, 0, "C")), true);
        assertEquals(100, nightly.time(), EXACT);
        assertEquals("C~A", nightly.timeCode());
        assertEquals(300, release.time(), EXACT);
        assertEquals("C", release.timeCode());
    }

    // T-656: another machine shows as +40 %
    // T-657: memory's real change is lost with the time's
    @Test
    public void t656_t657_resumeTakesTheTimeOver() {
        PointValue nightly = new PointValue(500, 400, 450, "A", 1000, 900, "A");
        assertEquals(new PointValue(500, 400, 700, "A", 1100, 900.0 * 1100 / 1000, "A"), nightly.resume(side(700, 1100, "A")));
        assertEquals(new PointValue(700, 400, 700, "B", 1100, 900, "B"), nightly.resume(side(700, 1100, "B")));
    }

    // T-656: the time is taken over although it is in another benchmark's scale
    @Test
    public void t656_resumeLooksAtTheTimesScale() {
        PointValue nightly = new PointValue(500, 400, 450, "A", 1000, 1000, "B");
        PointValue value = nightly.resume(side(700, 1100, "B"));
        assertEquals(700, value.time());
        assertEquals(1100, value.steadyMemory(), EXACT);
        assertEquals("B", value.timeCode());
    }
}
