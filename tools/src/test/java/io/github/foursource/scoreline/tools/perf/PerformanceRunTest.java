package io.github.foursource.scoreline.tools.perf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

public class PerformanceRunTest {
    private static final String COMMIT = "c".repeat(40);
    private static final String ROOT = "io.github.foursource.scoreline.";

    /** One version's results, filled benchmark by benchmark. */
    private static final class Version {
        private final List<Metric> metrics = new ArrayList<>();
        private final Map<String, String> code = new TreeMap<>();

        /** Adds a benchmark of the package {@code client} with one round per time and ten times as many bytes. */
        Version with(String classAndMethod, String parameters, String fingerprint, Double... times) {
            for (double time : times) {
                metrics.add(new Metric(classAndMethod + parameters, Metric.Kind.TIME, "ns/op", List.of(time)));
                metrics.add(new Metric(classAndMethod + parameters, Metric.Kind.ALLOCATION, "B/op", List.of(time * 10)));
            }
            code.put(ROOT + "client." + classAndMethod, fingerprint);
            return this;
        }
    }

    private static PerformanceRun run(boolean ownBenchmarks, Version before, Version after) {
        return PerformanceRun.of("v0.4.0", COMMIT, ownBenchmarks, before.metrics, after.metrics, before.code, after.code);
    }

    private static List<String> keys(PerformanceRun run) {
        return run.measurements().stream().map(measurement -> measurement.variant().key()).toList();
    }

    // T-611: the last round is used, or one rule for both: time takes the median, memory the mean; old and new mixed up
    @Test
    public void t611_takesTheComparedValuesOfBothVersions() {
        PerformanceRun run = run(false, new Version().with("ABenchmark.b01_a", "", "old", 10.0, 60.0, 20.0), new Version().with("ABenchmark.b01_a", "", "new", 40.0, 110.0, 60.0));
        BenchmarkVariant variant = new BenchmarkVariant(new BenchmarkName("b01", "a", "A", "client"), "");
        assertEquals(new PerformanceRun("v0.4.0", COMMIT, false, List.of(new Measurement(variant, new Measurement.Side(20, 300, "old"), new Measurement.Side(60, 700, "new")))), run);
    }

    // T-612: joined by the class name; the old name stays
    @Test
    public void t612_aMovedBenchmarkKeepsItsLine() {
        PerformanceRun run = run(false, new Version().with("OldBenchmark.b03_oldName", "[players=50]", "c", 1.0), new Version().with("NewBenchmark.b03_newName", "[players=50]", "c", 2.0));
        assertEquals(List.of("b03[players=50]"), keys(run));
        Measurement measurement = run.measurements().getFirst();
        assertEquals(new BenchmarkName("b03", "new name", "New", "client"), measurement.variant().name());
        assertEquals(1, measurement.baseline().timeNanos());
        assertEquals(2, measurement.current().timeNanos());
    }

    // T-613: a missing side becomes 0
    @Test
    public void t613_aBenchmarkOfOneVersionHasNoOtherSide() {
        PerformanceRun run = run(true, new Version().with("ABenchmark.b01_gone", "", "c", 1.0), new Version().with("ABenchmark.b02_new", "", "c", 2.0, 3.0));
        assertEquals(List.of("b01", "b02"), keys(run));
        assertNull(run.measurements().get(0).current());
        assertEquals("gone", run.measurements().get(0).variant().name().name());
        assertNull(run.measurements().get(1).baseline());
    }

    // T-614: one of the two conditions is dropped
    @ParameterizedTest
    @CsvSource({ "true, old, true", "true, new, false", "false, old, false" })
    public void t614_onlyOwnAndDifferentBenchmarksAreAJump(boolean ownBenchmarks, String oldCode, boolean isChanged) {
        PerformanceRun run = run(ownBenchmarks, new Version().with("ABenchmark.b01_a", "", oldCode, 1.0), new Version().with("ABenchmark.b01_a", "", "new", 1.0));
        assertEquals(isChanged, run.isBenchmarkChanged(run.measurements().getFirst()));
    }

    // T-614: a benchmark that one version lacks counts as changed
    @Test
    public void t614_aMissingSideIsNoJump() {
        PerformanceRun run = run(true, new Version().with("ABenchmark.b01_gone", "", "old", 1.0), new Version().with("ABenchmark.b02_new", "", "new", 1.0));
        assertFalse(run.isBenchmarkChanged(run.measurements().get(0)));
        assertFalse(run.isBenchmarkChanged(run.measurements().get(1)));
    }

    // T-615: sorted as text
    @Test
    public void t615_sortsNumbersByTheirValue() {
        Version version = new Version().with("ABenchmark.b100_a", "", "c", 1.0).with("ABenchmark.b09_a", "", "c", 1.0);
        for (int players : new int[] { 50, 1, 10 }) {
            version.with("ABenchmark.b03_a", "[players=" + players + "]", "c", 1.0);
        }
        assertEquals(List.of("b03[players=1]", "b03[players=10]", "b03[players=50]", "b09", "b100"), keys(run(false, version, version)));
    }

    // T-616: a gap becomes a wrong point that stays for good
    @Test
    public void t616_refusesIncompleteResults() {
        String name = "ABenchmark.b01_a";
        Version good = new Version().with(name, "", "c", 1.0, 2.0);

        Version noCode = new Version().with(name, "", "c", 1.0, 2.0);
        noCode.code.clear();
        assertRefused(name + " has no fingerprint", good, noCode);

        Version strangeName = new Version().with(name, "", "c", 1.0, 2.0);
        strangeName.metrics.replaceAll(metric -> new Metric("no benchmark", metric.kind(), metric.unit(), metric.samples()));
        assertRefused("no benchmark has no fingerprint", good, strangeName);

        Version noMemory = new Version().with(name, "", "c", 1.0, 2.0);
        noMemory.metrics.removeIf(metric -> metric.kind() == Metric.Kind.ALLOCATION);
        assertRefused(name + " has no memory", good, noMemory);

        Version otherUnit = new Version().with(name, "", "c", 1.0, 2.0);
        otherUnit.metrics.replaceAll(metric -> new Metric(metric.name(), metric.kind(), "us/op", metric.samples()));
        assertRefused(name + " is in us/op, not ns/op", good, otherUnit);

        assertRefused("b01 has 2 rounds in the baseline but 3 in the new code", good, new Version().with(name, "", "c", 1.0, 2.0, 3.0));
    }

    private static void assertRefused(String message, Version before, Version after) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> run(false, before, after)).getMessage());
    }

    // T-618: a field is lost; a comma as the decimal sign on a German computer
    @Test
    public void t618_aFileKeepsTheRun() {
        Version before = new Version().with("ABenchmark.b01_gone", "", "x", 1.25).with("ABenchmark.b03_a", "[players=50]", "old", 1234567.8);
        Version after = new Version().with("ABenchmark.b02_new", "", "y", 0.00001234567).with("ABenchmark.b03_a", "[players=50]", "new", 2.0);
        String json = run(true, before, after).toJson();
        assertTrue(json.contains("\"time\":1234570,"), json);
        assertTrue(json.contains("\"time\":0.0000123457,"), json);
        assertTrue(json.endsWith("}\n"), json);

        PerformanceRun read = PerformanceRun.fromJson(json);
        assertEquals(json, read.toJson());
        assertEquals(Arrays.asList(1.25, null, 1234570.0), read.measurements().stream().map(m -> m.baseline() == null ? null : m.baseline().timeNanos()).toList());
        assertEquals(run(true, before, after).measurements().stream().map(Measurement::variant).toList(), read.measurements().stream().map(Measurement::variant).toList());
        assertTrue(read.ownBenchmarks());
        assertEquals("v0.4.0", read.baseline());
        assertEquals(COMMIT, read.commit());
    }

    // T-619: a newer file is read half
    @Test
    public void t619_refusesAnotherFormat() {
        String json = run(false, new Version(), new Version()).toJson();
        assertEquals(0, PerformanceRun.fromJson(json).measurements().size());
        assertEquals("the file cannot be read: the file has format 2, this version reads 1",
                assertThrows(IllegalArgumentException.class, () -> PerformanceRun.fromJson(json.replace("\"format\":1", "\"format\":2"))).getMessage());
    }

    // T-619: broken text ends with a stack trace
    @ParameterizedTest
    @ValueSource(strings = { "", "{", "[]", "{}", "{\"format\":1}" })
    public void t619_refusesABrokenFile(String json) {
        String message = assertThrows(IllegalArgumentException.class, () -> PerformanceRun.fromJson(json)).getMessage();
        assertTrue(message.startsWith("the file cannot be read: "), message);
    }

    // T-620: a point depends on a branch's name
    @ParameterizedTest
    @ValueSource(strings = { "master", "", "cccccccccccccccccccccccccccccccccccccccC", "ccccccc" })
    public void t620_refusesAShortCommit(String commit) {
        assertEquals("not a full commit hash: " + commit, assertThrows(IllegalArgumentException.class, () -> new PerformanceRun("v0.4.0", commit, false, List.of())).getMessage());
    }
}
