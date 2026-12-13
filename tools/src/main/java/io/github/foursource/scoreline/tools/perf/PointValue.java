package io.github.foursource.scoreline.tools.perf;

/**
 * One benchmark's numbers at one point of the history.
 * <p>
 * A run's raw time depends on its machine, so only the ratio of its two versions counts: a point's time is the time of the point it was measured against, multiplied by that ratio. Memory hardly
 * depends on the machine, so it is the measured value. The steady values leave out the steps in which the benchmark itself changed; percentages are taken from them.
 * <p>
 * Between two neighbouring points the benchmark changed, for memory if their {@code code} differs, and for the time if their {@code timeCode} does, whichever points they were measured against.
 *
 * @param time the calculated time in nanoseconds
 * @param steadyTime the same without the steps of changed benchmarks
 * @param measuredTime the time this run measured, on its own machine
 * @param timeCode the fingerprint of the benchmark whose scale {@code time} is in; it changes only where each version ran its own benchmark
 * @param memory the measured bytes per call
 * @param steadyMemory the same without the steps of changed benchmarks
 * @param code the fingerprint of the benchmark this run measured
 */
public record PointValue(double time, double steadyTime, double measuredTime, String timeCode, double memory, double steadyMemory, String code) {
    /** Joins the codes of a scale that only this chain of points has. */
    private static final String JOINED = "~";

    /**
     * The first point of a line: everything as measured.
     *
     * @param side the measured version
     * @return the value
     */
    public static PointValue first(Measurement.Side side) {
        return new PointValue(side.timeNanos(), side.timeNanos(), side.timeNanos(), side.code(), side.memoryBytes(), side.memoryBytes(), side.code());
    }

    /**
     * The point after this one, measured against it.
     *
     * @param measurement the run's numbers, with both versions
     * @param isBenchmarkChanged see {@link PerformanceRun#isBenchmarkChanged}
     * @return the value
     */
    public PointValue next(Measurement measurement, boolean isBenchmarkChanged) {
        Measurement.Side old = measurement.baseline();
        Measurement.Side current = measurement.current();
        double ratio = current.timeNanos() / old.timeNanos();
        if (isBenchmarkChanged) {
            // After a fair change the time is still in an older benchmark's scale, which the new code alone would not tell
            String scale = timeCode.equals(old.code()) ? current.code() : current.code() + JOINED + timeCode;
            return new PointValue(time * ratio, steadyTime, current.timeNanos(), scale, current.memoryBytes(), steadyMemory, current.code());
        }
        // The point's own value while the benchmark is the same, so small differences between runs do not add up
        double before = code.equals(old.code()) ? memory : old.memoryBytes();
        return new PointValue(time * ratio, steadyTime * ratio, current.timeNanos(), timeCode, current.memoryBytes(), steadyMemoryAfter(before, current.memoryBytes()), current.code());
    }

    /**
     * A later point on this line whose run was measured against a point without this benchmark. The run does not say what happened since this point, and its time is from another machine, so the time
     * is taken over.
     *
     * @param side the run's new version
     * @return the value
     */
    public PointValue resume(Measurement.Side side) {
        double resumedTime = timeCode.equals(side.code()) ? time : side.timeNanos();
        double resumedMemory = code.equals(side.code()) ? steadyMemoryAfter(memory, side.memoryBytes()) : steadyMemory;
        return new PointValue(resumedTime, steadyTime, side.timeNanos(), side.code(), side.memoryBytes(), resumedMemory, side.code());
    }

    /**
     * Takes one step with the steady memory: by the ratio, or by the difference where one of the values is almost 0 and a ratio says nothing.
     *
     * @param before the memory before the step
     * @param after the memory after it
     * @return the new steady memory
     */
    private double steadyMemoryAfter(double before, double after) {
        if (Math.min(steadyMemory, Math.min(before, after)) < PerfCompare.ZERO_BYTES) {
            return Math.max(0, steadyMemory + after - before);
        }
        return steadyMemory * after / before;
    }
}
