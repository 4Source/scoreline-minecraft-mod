package io.github.foursource.scoreline.tools.perf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

public class MeasurementTest {
    // T-617: division by 0 in the chain
    @ParameterizedTest
    @CsvSource({ "0, 1", "-1, 1", "NaN, 1", "Infinity, 1", "1, -1", "1, NaN", "1, Infinity" })
    public void t617_refusesWhatCannotBeMeasured(double timeNanos, double memoryBytes) {
        assertEquals("not a measurement: " + timeNanos + " ns, " + memoryBytes + " B",
                assertThrows(IllegalArgumentException.class, () -> new Measurement.Side(timeNanos, memoryBytes, "a")).getMessage());
    }

    // T-617: a benchmark that allocates nothing is refused
    @Test
    public void t617_acceptsNoMemoryButNoMissingCode() {
        assertEquals(0, new Measurement.Side(1, 0, "a").memoryBytes());
        assertThrows(NullPointerException.class, () -> new Measurement.Side(1, 0, null));
    }
}
