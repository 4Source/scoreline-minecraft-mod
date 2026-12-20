package io.github.foursource.scoreline.tools.perf;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static io.github.foursource.scoreline.tools.perf.TestRuns.*;
import static org.junit.jupiter.api.Assertions.*;

public class ReleaseSummaryTest {
    private static List<String> rows(PerformanceHistory history) {
        return ReleaseSummary.markdown(history).lines().filter(line -> line.startsWith("| name")).toList();
    }

    // T-640: a fixed ten fails on a short list
    @Test
    public void t640_listsAtMostTenRows() {
        double[][] endings = new double[12][];
        Arrays.setAll(endings, i -> new double[] { 101 + i, 100 });
        List<String> rows = rows(changedTo(endings));
        assertEquals(10, rows.size());
        assertEquals("| name of b12 | b12 | +12 % | ±0 % |", rows.getFirst());
        assertEquals(3, rows(changedTo(Arrays.copyOf(endings, 3))).size());
    }

    // T-640: a benchmark that no longer exists at the top
    @Test
    public void t640_leavesOutEndedBenchmarks() {
        PerformanceHistory history = changedTo(new double[] { 900, 100 }, new double[] { 101, 100 });
        PerformanceHistory next = history.withRelease(run("v2", "c", line("b02", side(1, 100, "A"), side(1, 100, "A"))), "v3", DAY);
        assertEquals(List.of("| name of b02 | b02 | +1 % | ±0 % |"), rows(next));
    }

    // T-641: "−0 %"; a percentage from 0
    @Test
    public void t641_writesChangesWithASign() {
        assertEquals(List.of("| name of b01 | b01 | +12 % | −3 % |", "| name of b02 | b02 | ±0 % | ±0 % |"), rows(changedTo(new double[] { 112.3, 97 }, new double[] { 100.4, 99.6 })));

        PerformanceRun fromZero = run("v1", "b", line("b01[players=50]", side(1, 0, "A"), side(1, 48, "A")));
        assertEquals(List.of("| name of b01 | b01[players=50] | ±0 % | +48 B |"), rows(PerformanceHistory.start(fromZero, commit("a"), DAY).withRelease(fromZero, "v2", DAY)));
    }

    // T-641: "±0 B"; noise below 1 byte counts; a percentage from 0
    @Test
    public void t641_writesMemoryFromZeroInBytesFromEightBytesOn() {
        assertEquals("±0 %", memoryChange(0, 0));
        assertEquals("±0 %", memoryChange(0.0000073, 0.0000176));
        assertEquals("±0 %", memoryChange(0, 7));
        assertEquals("+8 B", memoryChange(0, 8));
        assertEquals("+8 B", memoryChange(0.9, 8));
        assertEquals("+200 %", memoryChange(1, 3));
        assertEquals("−100 %", memoryChange(100, 0.9));
    }

    /** The memory cell of a benchmark that went from the first to the last number of bytes. */
    private static String memoryChange(double first, double last) {
        PerformanceRun run = run("v1", "b", line("b01", side(1, first, "A"), side(1, last, "A")));
        return rows(PerformanceHistory.start(run, commit("a"), DAY).withRelease(run, "v2", DAY)).getFirst().split(" \\| ")[3].replace(" |", "");
    }

    // T-642: changed benchmarks read as faster or slower; compared with the nightly run before
    @Test
    public void t642_namesTheBenchmarksThatChanged() {
        PerformanceRun v1 = run("v1", "f", line("b01", side(1, 1, "A"), null), line("b02", side(1, 1, "A"), null), line("b03", side(1, 1, "A"), null), line("b05[n=1]", side(1, 1, "A"), null),
                line("b05[n=2]", side(1, 1, "A"), null));
        Measurement[] changed = { line("b01", side(1, 1, "A"), side(1, 1, "B")), line("b02", side(1, 1, "B"), side(1, 1, "B")), line("b03", side(1, 1, "A"), side(1, 1, "A")),
                line("b04", null, side(1, 1, "A")), line("b05[n=1]", side(1, 1, "A"), side(1, 1, "B")), line("b05[n=2]", side(1, 1, "A"), side(1, 1, "B")) };
        PerformanceHistory history = PerformanceHistory.start(v1, commit("a"), DAY).withNightly(own(run(commit("a"), "b", changed)), DAY).withRelease(own(run("v1", "b", changed)), "v2", DAY);
        String text = ReleaseSummary.markdown(history);
        assertTrue(text.startsWith("## Benchmarks that changed most since v1\n\n"), text);
        assertTrue(text.endsWith("|\n\nThe benchmark itself changed since v1: b01, b02, b05\n"), text);

        assertFalse(ReleaseSummary.markdown(changedTo(new double[] { 1, 1 })).contains("itself changed since"));
    }
}
