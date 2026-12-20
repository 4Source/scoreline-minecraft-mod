package io.github.foursource.scoreline.tools.perf;

import java.util.Comparator;
import java.util.List;

/**
 * How one line of the history changed from its first point to its last, without the steps in which the benchmark itself changed. The performance page calculates the same in
 * {@code docs/javascripts/performance-data.mjs}; the tests of both read one example.
 *
 * @param key the line, see {@link BenchmarkVariant#key()}
 * @param timeRatio the last time divided by the first
 * @param memoryRatio the last memory divided by the first, or {@code NaN} if it grew from 0 to {@value PerfCompare#FROM_ZERO_BYTES} bytes or more; a smaller growth from 0 counts as unchanged
 * @param memoryDifference the last memory less the first, in bytes; memory below {@value PerfCompare#ZERO_BYTES} byte is 0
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
            double firstMemory = withoutNoise(first.steadyMemory());
            double lastMemory = withoutNoise(last.steadyMemory());
            return new BenchmarkChange(key, last.steadyTime() / first.steadyTime(), memoryRatio(firstMemory, lastMemory), lastMemory - firstMemory);
        }).sorted(Comparator.comparingDouble(BenchmarkChange::rank).reversed()).toList();
    }

    /**
     * Takes away what the JVM allocates beside the benchmark. Divided by the calls, it leaves a tiny rest instead of 0.
     *
     * @param bytes the measured memory
     * @return 0 below {@value PerfCompare#ZERO_BYTES} byte, otherwise the same number
     */
    private static double withoutNoise(double bytes) {
        return bytes < PerfCompare.ZERO_BYTES ? 0 : bytes;
    }

    /**
     * Divides the last memory by the first, where that says something.
     *
     * @param first the first memory in bytes, without noise
     * @param last the last memory in bytes, without noise
     * @return the ratio; from 0 bytes {@code NaN} if the last memory is {@value PerfCompare#FROM_ZERO_BYTES} bytes or more, and 1 below
     */
    private static double memoryRatio(double first, double last) {
        if (first == 0) {
            return last >= PerfCompare.FROM_ZERO_BYTES ? Double.NaN : 1;
        }
        return last / first;
    }

    /** @return the larger of the two ratios; growth from 0 bytes counts as endlessly larger */
    private double rank() {
        return Math.max(timeRatio, Double.isNaN(memoryRatio) ? Double.POSITIVE_INFINITY : memoryRatio);
    }
}
