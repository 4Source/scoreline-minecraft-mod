package io.github.foursource.scoreline.client.ui.text;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

/**
 * Formatting one stat value, which the TAB view does once per player and stat column every frame. The frame's own benchmark formats only hours of playtime, so the other branches are measured here.
 */
@State(Scope.Thread)
public class StatValueFormatBenchmark {
    /** One branch of {@link StatValueFormat#format}; only {@link #b06_formatEveryBranch} takes it, so B-05 runs once. */
    @State(Scope.Thread)
    public static class Branch {
        @Param({ "seconds", "minutes", "hours", "days", "years", "largestCount" })
        public String branch;

        StatValueFormat format;
        long value;

        @Setup
        public void setUp() {
            // The largest value of each TIME unit before the next one takes over, and the longest COUNT
            switch (branch) {
            case "seconds" -> set(StatValueFormat.TIME, 19, " s");
            case "minutes" -> set(StatValueFormat.TIME, 1_199, " min");
            case "hours" -> set(StatValueFormat.TIME, 71_999, " h");
            case "days" -> set(StatValueFormat.TIME, 1_727_999, " d");
            // Vanilla stops counting at Integer.MAX_VALUE, about 3.4 years
            case "years" -> set(StatValueFormat.TIME, Integer.MAX_VALUE, " y");
            case "largestCount" -> set(StatValueFormat.COUNT, Long.MAX_VALUE, "807");
            default -> throw new IllegalStateException("unknown branch " + branch);
            }
        }

        /** Sets the input and checks that it takes the branch it is named after, so a change to the thresholds cannot quietly move it to another one. */
        private void set(StatValueFormat format, long value, String expectedEnd) {
            this.format = format;
            this.value = value;
            if (!format.format(value).endsWith(expectedEnd)) {
                throw new IllegalStateException(branch + ": " + format.format(value) + " does not end in \"" + expectedEnd + "\"");
            }
        }
    }

    /** About an hour and a half of playtime ("1.50 h"). */
    private long playTime;
    /** A few deaths. */
    private long deaths;

    @Setup
    public void setUp() {
        playTime = 108_000;
        deaths = 12;
    }

    // B-05: a formatter created per call (new DecimalFormat, NumberFormat.getIntegerInstance), which costs more than the formatting itself
    @Benchmark
    public void b05_formatRow(Blackhole blackhole) {
        blackhole.consume(StatValueFormat.TIME.format(playTime));
        blackhole.consume(StatValueFormat.COUNT.format(deaths));
    }

    // B-06: one branch made slower alone (the seconds through String.format, the years computing every unit again), or grouping by string inserts
    @Benchmark
    public String b06_formatEveryBranch(Branch input) {
        return input.format.format(input.value);
    }
}
