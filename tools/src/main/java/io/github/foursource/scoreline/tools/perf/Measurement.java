package io.github.foursource.scoreline.tools.perf;

import java.util.Objects;

/**
 * What one run measured for one line of the history, in both versions on the same machines.
 *
 * @param variant the benchmark and its parameter values
 * @param baseline the old version's numbers, or {@code null} if it does not have the benchmark
 * @param current the new version's numbers, or {@code null} if it no longer has the benchmark
 */
public record Measurement(BenchmarkVariant variant, Side baseline, Side current) {

    /**
     * One version's values over all rounds, see {@link PerfCompare#comparedValue}.
     *
     * @param timeNanos the time per call, above 0
     * @param memoryBytes the bytes allocated per call
     * @param code the fingerprint of the benchmark that this version ran, see {@link BenchmarkCode}
     */
    public record Side(double timeNanos, double memoryBytes, String code) {
        /**
         * @throws NullPointerException if the code is {@code null}
         * @throws IllegalArgumentException if a number cannot have been measured; the history divides by them
         */
        public Side {
            Objects.requireNonNull(code, "code");
            // Written so that NaN fails as well
            if (!(timeNanos > 0 && timeNanos < Double.POSITIVE_INFINITY && memoryBytes >= 0 && memoryBytes < Double.POSITIVE_INFINITY)) {
                throw new IllegalArgumentException("not a measurement: " + timeNanos + " ns, " + memoryBytes + " B");
            }
        }
    }
}
