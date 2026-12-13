package io.github.foursource.scoreline.tools.perf;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

public class PerformanceHistoryMainTest {
    @TempDir
    Path dir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(Object... args) {
        out.reset();
        err.reset();
        String[] texts = Arrays.stream(args).map(Object::toString).toArray(String[]::new);
        return PerformanceHistoryMain.run(texts, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private String err() {
        return err.toString(StandardCharsets.UTF_8).strip();
    }

    // T-610: a \r becomes part of a fingerprint; the file is not sorted
    @Test
    public void t610_codeWritesOneLinePerBenchmark() throws Exception {
        Path classes = new BenchmarkClasses(dir).compile("A", """
                package sample;
                import org.openjdk.jmh.annotations.Benchmark;
                public class A { @Benchmark public void b02_b() {} @Benchmark public void b01_a() {} }
                """, 1);
        Path file = dir.resolve("benchmarks.txt");
        assertEquals(0, run("code", classes, file));
        assertTrue(Files.readString(file).matches("sample\\.A\\.b01_a\t[0-9a-f]{12}\nsample\\.A\\.b02_b\t[0-9a-f]{12}\n"), Files.readString(file));
    }

    // T-610: wrong use passes silently
    @Test
    public void t610_refusesWrongArguments() {
        for (Object[] args : new Object[][] { {}, { "other", "a", "b" }, { "code", "a" }, { "code", "a", "b", "c" } }) {
            assertEquals(2, run(args));
            assertEquals(PerformanceHistoryMain.USAGE, err());
        }
        Path missing = dir.resolve("missing");
        assertEquals(2, run("code", missing, dir.resolve("benchmarks.txt")));
        assertEquals(missing + ": not a folder", err());
    }

    // T-610: a file that cannot be written ends with a stack trace
    @Test
    public void t610_namesAnOutputThatCannotBeWritten() throws Exception {
        Path classes = new BenchmarkClasses(dir).compile("A", "package sample; public class A { @org.openjdk.jmh.annotations.Benchmark public void b01_a() {} }", 1);
        Path file = dir.resolve("missing").resolve("benchmarks.txt");
        assertEquals(2, run("code", classes, file));
        assertEquals("cannot read or write " + file + ": NoSuchFileException", err());
    }

    /** The folder that {@code compare-performance.sh} leaves, with one benchmark and one round. */
    private Path perfFolder() throws Exception {
        Path perf = Files.createDirectories(dir.resolve("perf"));
        for (String version : new String[] { "baseline", "new" }) {
            Path folder = Files.createDirectories(perf.resolve(version));
            Files.writeString(folder.resolve("benchmarks.txt"), "io.github.foursource.scoreline.client.ABenchmark.b01_a\t0123456789ab\n");
            Files.writeString(Files.createDirectories(folder.resolve("round-1")).resolve("jmh.json"), """
                    [{"benchmark": "io.github.foursource.scoreline.client.ABenchmark.b01_a", "primaryMetric": {"score": 10.0, "scoreUnit": "ns/op"},
                      "secondaryMetrics": {"gc.alloc.rate.norm": {"score": 24.0, "scoreUnit": "B/op"}}}]
                    """);
        }
        return perf;
    }

    // T-620: the marker is ignored
    @Test
    public void t620_runWritesTheMedians() throws Exception {
        Path perf = perfFolder();
        Path file = dir.resolve("run.json");
        assertEquals(0, run("run", perf, "v0.4.0", TestRuns.commit("c"), file), err());
        PerformanceRun written = PerformanceRun.fromJson(Files.readString(file));
        assertEquals("v0.4.0", written.baseline());
        assertEquals(TestRuns.commit("c"), written.commit());
        assertFalse(written.ownBenchmarks());
        assertEquals(TestRuns.side(10, 24, "0123456789ab"), written.measurements().getFirst().current());

        Files.createFile(perf.resolve("fallback"));
        assertEquals(0, run("run", perf, "v0.4.0", TestRuns.commit("c"), file), err());
        assertTrue(PerformanceRun.fromJson(Files.readString(file)).ownBenchmarks());
    }

    // T-620: an empty run is published
    @Test
    public void t620_runRefusesMissingResults() throws Exception {
        Path perf = perfFolder();
        Path file = dir.resolve("run.json");
        Files.delete(perf.resolve("new").resolve("benchmarks.txt"));
        assertEquals(2, run("run", perf, "v0.4.0", TestRuns.commit("c"), file));
        assertTrue(err().endsWith("benchmarks.txt: NoSuchFileException"), err());

        Files.delete(perf.resolve("new").resolve("round-1").resolve("jmh.json"));
        Files.delete(perf.resolve("baseline").resolve("round-1").resolve("jmh.json"));
        Files.createFile(perf.resolve("new").resolve("benchmarks.txt"));
        assertEquals(2, run("run", perf, "v0.4.0", TestRuns.commit("c"), file));
        assertEquals(perf + ": no round has results", err());
        assertFalse(Files.exists(file));
    }
}
