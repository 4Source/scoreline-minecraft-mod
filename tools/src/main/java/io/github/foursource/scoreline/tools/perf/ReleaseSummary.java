package io.github.foursource.scoreline.tools.perf;

import java.util.List;

/** Writes the part of a release run's summary that looks at all releases: what changed most since the history's start. It only informs. */
public final class ReleaseSummary {
    /** The rows of the table. */
    private static final int SHOWN = 10;

    private ReleaseSummary() {}

    /**
     * Writes the summary of the history's newest point.
     *
     * @param history the history, whose newest point is the release
     * @return the summary in Markdown
     */
    public static String markdown(PerformanceHistory history) {
        HistoryPoint release = history.points().getLast();
        StringBuilder text = new StringBuilder("## Benchmarks that changed most since " + history.points().getFirst().name() + "\n\n");
        text.append("Without the steps in which a benchmark itself changed. Nothing fails on this table.\n\n");
        text.append("| Benchmark | ID | Time | Memory |\n| --- | --- | ---: | ---: |\n");
        BenchmarkChange.worstFirst(history).stream().filter(change -> release.values().containsKey(change.key())).limit(SHOWN).forEach(change -> {
            String memory = Double.isNaN(change.memoryRatio()) ? signed(change.memoryDifference(), "B") : percent(change.memoryRatio());
            text.append("| " + named(history, change.key()) + " | " + percent(change.timeRatio()) + " | " + memory + " |\n");
        });

        HistoryPoint before = history.points().stream().filter(point -> point.kind() == HistoryPoint.Kind.RELEASE && point != release).toList().getLast();
        List<String> changed = release.values().keySet().stream().filter(key -> before.values().containsKey(key) && !before.values().get(key).code().equals(release.values().get(key).code()))
                .map(key -> history.benchmarks().get(key).name().id()).distinct().toList();
        if (!changed.isEmpty()) {
            text.append("\nThe benchmark itself changed since " + before.name() + ": " + String.join(", ", changed) + "\n");
        }
        return text.toString();
    }

    /**
     * Names a line in the table's first two cells.
     *
     * @param history the history
     * @param key the line
     * @return the name and the key
     */
    private static String named(PerformanceHistory history, String key) {
        return history.benchmarks().get(key).name().name() + " | " + key;
    }

    /**
     * Writes a ratio as a change.
     *
     * @param ratio the ratio
     * @return for example {@code +12 %}
     */
    private static String percent(double ratio) {
        return signed((ratio - 1) * 100, "%");
    }

    /**
     * Writes a whole number that always has a sign.
     *
     * @param value the number, rounded here
     * @param unit the unit after it
     * @return for example {@code −3 %} or {@code ±0 %}
     */
    private static String signed(double value, String unit) {
        long rounded = Math.round(value);
        return List.of("−", "±", "+").get(Long.signum(rounded) + 1) + Math.abs(rounded) + " " + unit;
    }
}
