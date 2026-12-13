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
}
