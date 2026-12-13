package io.github.foursource.scoreline.tools.perf;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Every benchmark's time and memory over the releases and nightly runs: {@code performance.json}, which the performance page draws.
 * <p>
 * It decides what a point builds on. Releases build on releases. A nightly run builds on the newest point at the commit it was measured against, which is the last nightly run or the last release.
 *
 * @param benchmarks the lines by {@link BenchmarkVariant#key()}, sorted, with the names of the newest run that has them
 * @param points the points in the order they were added
 */
public record PerformanceHistory(Map<String, BenchmarkVariant> benchmarks, List<HistoryPoint> points) {

    /** Sorts the benchmarks and copies the points. */
    public PerformanceHistory {
        Map<String, BenchmarkVariant> sorted = new LinkedHashMap<>();
        benchmarks.values().stream().sorted().forEach(variant -> sorted.put(variant.key(), variant));
        benchmarks = Collections.unmodifiableMap(sorted);
        points = List.copyOf(points);
    }

    /**
     * Starts a history with the old version of a release's run.
     *
     * @param run the run, whose baseline is a release's name
     * @param baselineCommit that release's commit
     * @param date that release's date
     * @return a history with this one point
     */
    public static PerformanceHistory start(PerformanceRun run, String baselineCommit, LocalDate date) {
        Map<String, BenchmarkVariant> benchmarks = new HashMap<>();
        Map<String, PointValue> values = new LinkedHashMap<>();
        for (Measurement measurement : run.measurements()) {
            if (measurement.baseline() != null) {
                benchmarks.put(measurement.variant().key(), measurement.variant());
                values.put(measurement.variant().key(), PointValue.first(measurement.baseline()));
            }
        }
        return new PerformanceHistory(benchmarks, List.of(new HistoryPoint(HistoryPoint.Kind.RELEASE, run.baseline(), baselineCommit, "", date, values)));
    }

    /**
     * Adds a release.
     *
     * @param run its run, measured against the release before it
     * @param name its name
     * @param date its date
     * @return the history with the release, or this one if it is already there
     * @throws IllegalArgumentException if the run was not measured against the newest release here
     */
    public PerformanceHistory withRelease(PerformanceRun run, String name, LocalDate date) {
        if (newest(point -> point.name().equals(name)) != null) {
            return this;
        }
        HistoryPoint base = newest(point -> point.kind() == HistoryPoint.Kind.RELEASE);
        if (base == null || !base.name().equals(run.baseline())) {
            throw new IllegalArgumentException(name + " was measured against " + run.baseline() + ", but the newest release in the history is " + (base == null ? "missing" : base.name()));
        }
        return with(run, HistoryPoint.Kind.RELEASE, name, date, base);
    }

    /**
     * Adds a nightly run.
     *
     * @param run the run, measured against a commit
     * @param date its date
     * @return the history with the run, or this one if the commit's nightly run is already there
     * @throws IllegalArgumentException if no point has the commit it was measured against
     */
    public PerformanceHistory withNightly(PerformanceRun run, LocalDate date) {
        if (newest(point -> point.kind() == HistoryPoint.Kind.NIGHTLY && point.commit().equals(run.commit())) != null) {
            return this;
        }
        HistoryPoint base = newest(point -> point.commit().equals(run.baseline()));
        if (base == null) {
            throw new IllegalArgumentException("the run was measured against " + run.baseline() + ", which is no point of the history");
        }
        return with(run, HistoryPoint.Kind.NIGHTLY, "", date, base);
    }

    /**
     * Adds a point.
     *
     * @param run the run
     * @param kind a release or a nightly run
     * @param name the release's name, or empty
     * @param date the point's date
     * @param base the point the run was measured against
     * @return the history with the point
     */
    private PerformanceHistory with(PerformanceRun run, HistoryPoint.Kind kind, String name, LocalDate date, HistoryPoint base) {
        Map<String, BenchmarkVariant> allBenchmarks = new HashMap<>(benchmarks);
        Map<String, PointValue> values = new LinkedHashMap<>();
        for (Measurement measurement : run.measurements()) {
            if (measurement.current() != null) {
                String key = measurement.variant().key();
                allBenchmarks.put(key, measurement.variant());
                values.put(key, value(run, measurement, base));
            }
        }
        List<HistoryPoint> allPoints = new ArrayList<>(points);
        allPoints.add(new HistoryPoint(kind, name, run.commit(), run.baseline(), date, values));
        return new PerformanceHistory(allBenchmarks, allPoints);
    }

    /**
     * Calculates one benchmark's value at a new point.
     *
     * @param run the run
     * @param measurement the benchmark's numbers in it, with the new version's
     * @param base the point the run was measured against
     * @return the value
     */
    private PointValue value(PerformanceRun run, Measurement measurement, HistoryPoint base) {
        String key = measurement.variant().key();
        PointValue before = base.values().get(key);
        if (before != null && measurement.baseline() != null) {
            return before.next(measurement, run.isBenchmarkChanged(measurement));
        }
        HistoryPoint earlier = newest(point -> point.values().containsKey(key));
        return earlier == null ? PointValue.first(measurement.current()) : earlier.values().get(key).resume(measurement.current());
    }

    /**
     * Looks for a point.
     *
     * @param condition what it must be
     * @return the last added one, or {@code null}
     */
    private HistoryPoint newest(Predicate<HistoryPoint> condition) {
        return points.reversed().stream().filter(condition).findFirst().orElse(null);
    }

    /** @return the history as a file */
    public String toJson() {
        JsonObject root = HistoryJson.create();
        JsonObject names = new JsonObject();
        benchmarks.forEach((key, variant) -> {
            JsonObject entry = PerformanceRun.variantToJson(variant);
            // For the page only, which so needs no list of areas of its own
            entry.addProperty("area", variant.name().area());
            names.add(key, entry);
        });
        root.add("benchmarks", names);

        JsonArray list = new JsonArray();
        for (HistoryPoint point : points) {
            JsonObject entry = new JsonObject();
            entry.addProperty("kind", point.kind().name().toLowerCase(Locale.ROOT));
            entry.addProperty("name", point.name());
            entry.addProperty("commit", point.commit());
            entry.addProperty("comparedWith", point.comparedWith());
            entry.addProperty("date", point.date().toString());
            JsonObject values = new JsonObject();
            point.values().forEach((key, value) -> values.add(key, valueToJson(value)));
            entry.add("values", values);
            list.add(entry);
        }
        root.add("points", list);
        return HistoryJson.write(root);
    }

    /**
     * Reads a history from its file.
     *
     * @param json the file's text
     * @return the history
     * @throws IllegalArgumentException if the text is not such a file
     */
    public static PerformanceHistory fromJson(String json) {
        return HistoryJson.read(json, root -> {
            Map<String, BenchmarkVariant> benchmarks = new HashMap<>();
            root.getAsJsonObject("benchmarks").asMap().forEach((key, names) -> benchmarks.put(key, PerformanceRun.variantFromJson(names.getAsJsonObject())));
            List<HistoryPoint> points = new ArrayList<>();
            for (JsonElement element : root.getAsJsonArray("points")) {
                JsonObject entry = element.getAsJsonObject();
                Map<String, PointValue> values = new LinkedHashMap<>();
                entry.getAsJsonObject("values").asMap().forEach((key, value) -> values.put(key, valueFromJson(value.getAsJsonObject())));
                points.add(new HistoryPoint(HistoryPoint.Kind.valueOf(entry.get("kind").getAsString().toUpperCase(Locale.ROOT)), entry.get("name").getAsString(), entry.get("commit").getAsString(),
                        entry.get("comparedWith").getAsString(), LocalDate.parse(entry.get("date").getAsString()), values));
            }
            return new PerformanceHistory(benchmarks, points);
        });
    }

    /**
     * Writes one value. The steady values and the time's code are left out where they say nothing new, which is most of the time and makes the file much smaller.
     *
     * @param value the value
     * @return the value as JSON
     */
    private static JsonObject valueToJson(PointValue value) {
        JsonObject json = new JsonObject();
        BigDecimal time = HistoryJson.number(value.time());
        BigDecimal steadyTime = HistoryJson.number(value.steadyTime());
        BigDecimal memory = HistoryJson.number(value.memory());
        BigDecimal steadyMemory = HistoryJson.number(value.steadyMemory());
        json.addProperty("time", time);
        if (!steadyTime.equals(time)) {
            json.addProperty("steadyTime", steadyTime);
        }
        json.addProperty("measuredTime", HistoryJson.number(value.measuredTime()));
        if (!value.timeCode().equals(value.code())) {
            json.addProperty("timeCode", value.timeCode());
        }
        json.addProperty("memory", memory);
        if (!steadyMemory.equals(memory)) {
            json.addProperty("steadyMemory", steadyMemory);
        }
        json.addProperty("code", value.code());
        return json;
    }

    /**
     * Reads what {@link #valueToJson} wrote.
     *
     * @param json the value as JSON
     * @return the value
     */
    private static PointValue valueFromJson(JsonObject json) {
        return new PointValue(json.get("time").getAsDouble(), either(json, "steadyTime", "time").getAsDouble(), json.get("measuredTime").getAsDouble(), either(json, "timeCode", "code").getAsString(),
                json.get("memory").getAsDouble(), either(json, "steadyMemory", "memory").getAsDouble(), json.get("code").getAsString());
    }

    /**
     * Reads a field that may be left out.
     *
     * @param json the object
     * @param key the field
     * @param otherwise the field with the same value if the first is left out
     * @return the field's value
     */
    private static JsonElement either(JsonObject json, String key, String otherwise) {
        return json.get(json.has(key) ? key : otherwise);
    }
}
