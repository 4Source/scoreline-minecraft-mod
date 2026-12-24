package io.github.foursource.scoreline.tools.perf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * One comparison of two versions, reduced to the compared values: what a release run or a nightly run hands on to the benchmarks' history.
 *
 * @param baseline what the new code was measured against: a release's name such as {@code v0.5.0}, or a commit's full hash in a nightly run
 * @param commit the measured commit's full hash
 * @param ownBenchmarks whether each version ran its own benchmarks, because the new ones do not compile against the baseline
 * @param measurements one per benchmark and parameter values, sorted
 */
public record PerformanceRun(String baseline, String commit, boolean ownBenchmarks, List<Measurement> measurements) {
    /** A metric's name: class and method, then the parameters. */
    private static final Pattern METRIC_NAME = Pattern.compile("\\w+\\.([^\\[]+)(?:\\[(.*)])?");
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}");
    private static final String TIME_UNIT = "ns/op";

    /**
     * Copies the list.
     *
     * @throws IllegalArgumentException if the commit is not a full hash, so a point never depends on a branch's name
     */
    public PerformanceRun {
        if (!COMMIT.matcher(commit).matches()) {
            throw new IllegalArgumentException("not a full commit hash: " + commit);
        }
        measurements = List.copyOf(measurements);
    }

    /**
     * Reduces the rounds of a comparison.
     *
     * @param baseline see {@link #baseline()}
     * @param commit see {@link #commit()}
     * @param ownBenchmarks see {@link #ownBenchmarks()}
     * @param baselineMetrics the old version's metrics of all rounds
     * @param currentMetrics the new version's metrics of all rounds
     * @param baselineCode the old version's fingerprints, from {@link BenchmarkCode#fingerprints}
     * @param currentCode the new version's fingerprints
     * @return the run
     * @throws IllegalArgumentException if a benchmark lacks its time, memory or fingerprint, or the versions have different numbers of rounds
     */
    public static PerformanceRun of(String baseline, String commit, boolean ownBenchmarks, List<Metric> baselineMetrics, List<Metric> currentMetrics, Map<String, String> baselineCode,
            Map<String, String> currentCode) {
        Map<String, Result> before = results(baselineMetrics, baselineCode);
        Map<String, Result> after = results(currentMetrics, currentCode);

        Map<BenchmarkVariant, Measurement> measurements = new TreeMap<>();
        Stream.concat(after.keySet().stream(), before.keySet().stream()).distinct().forEach(key -> {
            Result old = before.get(key);
            Result current = after.get(key);
            if (old != null && current != null && old.rounds() != current.rounds()) {
                throw new IllegalArgumentException(key + " has " + old.rounds() + " rounds in the baseline but " + current.rounds() + " in the new code");
            }
            // The names come from the new version while it has the benchmark
            BenchmarkVariant variant = (current == null ? old : current).variant();
            measurements.put(variant, new Measurement(variant, old == null ? null : old.side(), current == null ? null : current.side()));
        });
        return new PerformanceRun(baseline, commit, ownBenchmarks, List.copyOf(measurements.values()));
    }

    /**
     * One version's result for one line.
     *
     * @param variant the benchmark and its parameter values
     * @param side the compared values
     * @param rounds how many rounds they are taken over
     */
    private record Result(BenchmarkVariant variant, Measurement.Side side, int rounds) {}

    /**
     * Puts one version's times, memory and fingerprints together.
     *
     * @param metrics the metrics of all rounds
     * @param code the fingerprints by qualified method
     * @return the results by {@link BenchmarkVariant#key()}
     */
    private static Map<String, Result> results(List<Metric> metrics, Map<String, String> code) {
        // A metric's name has only the simple class; an ID is unique within a version
        Map<String, String> methodsById = new HashMap<>();
        code.keySet().forEach(method -> methodsById.put(BenchmarkName.of(method).id(), method));

        Map<String, Metric> merged = PerfCompare.merge(metrics);
        Map<String, Result> results = new HashMap<>();
        for (Metric time : merged.values()) {
            if (time.kind() != Metric.Kind.TIME) {
                continue;
            }
            Metric memory = merged.get(Metric.key(time.name(), Metric.Kind.ALLOCATION));
            Matcher name = METRIC_NAME.matcher(time.name());
            String method = name.matches() ? methodsById.get(name.group(1).split("_", 2)[0]) : null;
            if (method == null) {
                throw new IllegalArgumentException(time.name() + " has no fingerprint");
            }
            if (memory == null) {
                throw new IllegalArgumentException(time.name() + " has no memory");
            }
            if (!time.unit().equals(TIME_UNIT)) {
                throw new IllegalArgumentException(time.name() + " is in " + time.unit() + ", not " + TIME_UNIT);
            }
            BenchmarkVariant variant = new BenchmarkVariant(BenchmarkName.of(method), name.group(2) == null ? "" : name.group(2));
            Measurement.Side side = new Measurement.Side(PerfCompare.comparedValue(time), PerfCompare.comparedValue(memory), code.get(method));
            results.put(variant.key(), new Result(variant, side, time.samples().size()));
        }
        return results;
    }

    /**
     * Whether the step between the two versions says nothing about the mod, because each ran another benchmark.
     *
     * @param measurement one of this run's measurements
     * @return whether each version ran its own benchmark and they differ
     */
    public boolean isBenchmarkChanged(Measurement measurement) {
        return ownBenchmarks && measurement.baseline() != null && measurement.current() != null && !measurement.baseline().code().equals(measurement.current().code());
    }

    /** @return the run as a file */
    public String toJson() {
        JsonObject root = HistoryJson.create();
        root.addProperty("baseline", baseline);
        root.addProperty("commit", commit);
        root.addProperty("ownBenchmarks", ownBenchmarks);
        JsonArray list = new JsonArray();
        for (Measurement measurement : measurements) {
            JsonObject entry = variantToJson(measurement.variant());
            entry.add("baseline", sideToJson(measurement.baseline()));
            entry.add("current", sideToJson(measurement.current()));
            list.add(entry);
        }
        root.add("measurements", list);
        return HistoryJson.write(root);
    }

    /**
     * Reads a run from its file.
     *
     * @param json the file's text
     * @return the run
     * @throws IllegalArgumentException if the text is not such a file
     */
    public static PerformanceRun fromJson(String json) {
        return HistoryJson.read(json, root -> {
            List<Measurement> measurements = new ArrayList<>();
            for (JsonElement element : root.getAsJsonArray("measurements")) {
                JsonObject entry = element.getAsJsonObject();
                measurements.add(new Measurement(variantFromJson(entry), sideFromJson(entry.get("baseline")), sideFromJson(entry.get("current"))));
            }
            return new PerformanceRun(root.get("baseline").getAsString(), root.get("commit").getAsString(), root.get("ownBenchmarks").getAsBoolean(), measurements);
        });
    }

    /**
     * Writes a benchmark's names, as the history's file has them too.
     *
     * @param variant the benchmark and its parameter values
     * @return the names as JSON
     */
    static JsonObject variantToJson(BenchmarkVariant variant) {
        JsonObject json = new JsonObject();
        json.addProperty("id", variant.name().id());
        json.addProperty("name", variant.name().name());
        json.addProperty("class", variant.name().className());
        json.addProperty("package", variant.name().packageName());
        json.addProperty("parameters", variant.parameters());
        return json;
    }

    /**
     * Reads what {@link #variantToJson} wrote.
     *
     * @param json the names as JSON
     * @return the benchmark and its parameter values
     */
    static BenchmarkVariant variantFromJson(JsonObject json) {
        BenchmarkName name = new BenchmarkName(json.get("id").getAsString(), json.get("name").getAsString(), json.get("class").getAsString(), json.get("package").getAsString());
        return new BenchmarkVariant(name, json.get("parameters").getAsString());
    }

    /**
     * Writes one version's numbers.
     *
     * @param side the numbers, or {@code null}
     * @return the numbers as JSON; {@code null} leaves the field out
     */
    private static JsonObject sideToJson(Measurement.Side side) {
        if (side == null) {
            return null;
        }
        JsonObject json = new JsonObject();
        json.addProperty("time", HistoryJson.number(side.timeNanos()));
        json.addProperty("memory", HistoryJson.number(side.memoryBytes()));
        json.addProperty("code", side.code());
        return json;
    }

    /**
     * Reads one version's numbers.
     *
     * @param json the field, or {@code null} if it is left out
     * @return the numbers, or {@code null}
     */
    private static Measurement.Side sideFromJson(JsonElement json) {
        if (json == null) {
            return null;
        }
        JsonObject side = json.getAsJsonObject();
        return new Measurement.Side(side.get("time").getAsDouble(), side.get("memory").getAsDouble(), side.get("code").getAsString());
    }
}
