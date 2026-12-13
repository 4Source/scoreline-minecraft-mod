package io.github.foursource.scoreline.tools.perf;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Short ways to write runs and histories in a test. Commits are one letter, repeated. */
final class TestRuns {
    static final LocalDate DAY = LocalDate.of(2026, 12, 13);

    private TestRuns() {}

    /** The full hash for a letter. */
    static String commit(String letter) {
        return letter.repeat(40);
    }

    /** One line; {@code id} may have parameters, as in {@code b03[players=50]}. */
    static Measurement line(String id, Measurement.Side baseline, Measurement.Side current) {
        String[] parts = id.split("[\\[\\]]");
        return new Measurement(new BenchmarkVariant(new BenchmarkName(parts[0], "name of " + parts[0], "Sample", "client"), parts.length > 1 ? parts[1] : ""), baseline, current);
    }

    static Measurement.Side side(double timeNanos, double memoryBytes, String code) {
        return new Measurement.Side(timeNanos, memoryBytes, code);
    }

    static PerformanceRun run(String baseline, String commitLetter, Measurement... lines) {
        return new PerformanceRun(baseline, commit(commitLetter), false, List.of(lines));
    }

    /** The same run, but each version ran its own benchmarks. */
    static PerformanceRun own(PerformanceRun run) {
        return new PerformanceRun(run.baseline(), run.commit(), true, run.measurements());
    }

    /** A history from v1 to v2, where line {@code b<i>} goes from 100 ns and 100 bytes to the two numbers of row i. */
    static PerformanceHistory changedTo(double[]... endings) {
        List<Measurement> lines = new ArrayList<>();
        for (int i = 0; i < endings.length; i++) {
            lines.add(line(String.format("b%02d", i + 1), side(100, 100, "A"), side(endings[i][0], endings[i][1], "A")));
        }
        PerformanceRun run = run("v1", "b", lines.toArray(Measurement[]::new));
        return PerformanceHistory.start(run, commit("a"), DAY).withRelease(run, "v2", DAY);
    }
}
