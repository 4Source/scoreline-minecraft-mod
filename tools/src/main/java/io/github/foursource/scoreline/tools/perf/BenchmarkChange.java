package io.github.foursource.scoreline.tools.perf;

import java.util.Comparator;
import java.util.List;

/**
 * How one line of the history changed from its first point to its last, without the steps in which the benchmark itself changed. The performance page calculates the same in
 * {@code docs/javascripts/performance-data.mjs}; the tests of both read one example.
 *
 * @param key the line, see {@link BenchmarkVariant#key()}
 * @param timeRatio the last time divided by the first
 * @param memoryRatio the last memory divided by the first, or {@code NaN} if the line started at almost 0 bytes
 * @param memoryDifference the last memory less the first, in bytes
 */
public record BenchmarkChange(String key, double timeRatio, double memoryRatio, double memoryDifference) {

    /**
     * Compares every line's ends.
     *
     * @param history the history
     * @return one change per line, those that got slower or bigger first; equal ones in the order of the benchmarks
     */
    public static List<BenchmarkChange> worstFirst(PerformanceHistory history) {
        return history.benchmarks().keySet().stream().map(key -> {
            List<PointValue> line = history.points().stream().filter(point -> point.values().containsKey(key)).map(point -> point.values().get(key)).toList();
            PointValue first = line.getFirst();
            PointValue last = line.getLast();
            double memoryRatio = first.steadyMemory() < PerfCompare.ZERO_BYTES ? Double.NaN : last.steadyMemory() / first.steadyMemory();
            return new BenchmarkChange(key, last.steadyTime() / first.steadyTime(), memoryRatio, last.steadyMemory() - first.steadyMemory());
        }).sorted(Comparator.comparingDouble(BenchmarkChange::rank).reversed()).toList();
    }

    /** @return the larger of the two ratios; memory from 0 counts as endlessly larger from {@value PerfCompare#FROM_ZERO_BYTES} bytes on, and as unchanged below */
    private double rank() {
        double fromZero = memoryDifference >= PerfCompare.FROM_ZERO_BYTES ? Double.POSITIVE_INFINITY : 1;
        return Math.max(timeRatio, Double.isNaN(memoryRatio) ? fromZero : memoryRatio);
    }
}
