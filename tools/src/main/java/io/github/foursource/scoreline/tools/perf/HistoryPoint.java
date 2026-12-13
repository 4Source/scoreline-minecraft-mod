package io.github.foursource.scoreline.tools.perf;

import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One release or nightly run in the benchmarks' history.
 *
 * @param kind which of the two
 * @param name the release's name, for example {@code v0.5.0}; empty for a nightly run
 * @param commit the full hash of the measured commit; for a release that is not the tag's, which is made later
 * @param comparedWith what it was measured against: the release's name or the commit; empty for the history's first point
 * @param date when a release was tagged or a nightly run was added
 * @param values the numbers by {@link BenchmarkVariant#key()}
 */
public record HistoryPoint(Kind kind, String name, String commit, String comparedWith, LocalDate date, Map<String, PointValue> values) {
    /** What a point stands for. */
    public enum Kind {
        /** A published version. */
        RELEASE,
        /** A nightly run on {@code master}. */
        NIGHTLY
    }

    /** Copies the values and keeps their order. */
    public HistoryPoint {
        values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }
}
