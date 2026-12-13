package io.github.foursource.scoreline.tools.perf;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

/** Compiles small benchmark classes and changes one place at a time; every number in them occurs once. */
public class BenchmarkCodeTest {
    private static final String FIRST = "sample.SampleBenchmark.b01_first";
    private static final String SECOND = "sample.SampleBenchmark.b02_second";

    /** One benchmark that uses every way to reach code, and one that only uses its own class's state. */
    private static final String SOURCE = """
            package sample;
            import org.openjdk.jmh.annotations.*;
            public class SampleBenchmark extends Base {
                @Param({ "102" }) int own;
                int typed;
                @Setup public void ownSetup() { own += 103; }
                @TearDown public void ownTearDown() { own += 104; }
                @Benchmark public int b01_first(State state, int plain) {
                    Runnable lambda = () -> own += 105;
                    java.util.function.Supplier<Object> created = Referenced::new;
                    Outside.callBack(new Fake());
                    OnlyNamed[] named = new OnlyNamed[1];
                    return 106 + helper() + inherited() + Constants.VALUES[0] + Outside.value() + lambda.hashCode() + created.hashCode();
                }
                static int helper() { return 107; }
                static int helper(int overload) { return 120; }
                @Benchmark public int b02_second() { return 108; }
                static int unused() { return 109; }
            }
            class Base {
                @Setup public void baseSetup() { System.out.println(110); }
                int inherited() { return 111; }
            }
            class StateBase {
                @Param({ "112" }) int shared;
                int sharedTyped;
                @Setup public void sharedSetup() { shared += 113; }
            }
            class State extends StateBase {
                @Param({ "114" }) int field;
                @Setup public void setup() { field += 115; }
            }
            class FakeBase {
                public int inheritedCallback() { return 116; }
            }
            class Fake extends FakeBase implements Callback {
                public int callback() { return 117; }
                static int unused() { return 118; }
            }
            class Constants {
                static final int[] VALUES = { 101 };
            }
            class OnlyNamed {
                int neverCalled() { return 121; }
            }
            class Referenced {
                public int callback() { return 119; }
            }
            """;

    @TempDir
    Path dir;

    private Path compile(String source, int outsideValue) throws Exception {
        return new BenchmarkClasses(dir).compile("SampleBenchmark", source, outsideValue);
    }

    private Map<String, String> fingerprints(String source) throws Exception {
        return BenchmarkCode.fingerprints(compile(source, 1));
    }

    /** The sample with one part replaced, which must be in it. */
    private static String changed(String part, String replacement) {
        assertTrue(SOURCE.contains(part), part);
        return SOURCE.replace(part, replacement);
    }

    // T-598: line numbers are hashed
    @Test
    public void t598_movedCodeKeepsItsFingerprint() throws Exception {
        Map<String, String> before = fingerprints(SOURCE);
        assertEquals(Set.of(FIRST, SECOND), before.keySet());
        assertTrue(before.get(FIRST).matches("[0-9a-f]{12}"), before.get(FIRST));
        assertEquals(before, fingerprints(changed("{ return 10", "{ // a comment\n\n return 10")));
    }

    // T-599: one fingerprint per class
    @Test
    public void t599_onlyTheChangedBenchmarkDiffers() throws Exception {
        Map<String, String> before = fingerprints(SOURCE);
        Map<String, String> after = fingerprints(changed("return 106", "return 206"));
        assertNotEquals(before.get(FIRST), after.get(FIRST));
        assertEquals(before.get(SECOND), after.get(SECOND));
    }

    // T-600: only direct calls are followed
    // T-601: the prepared input is not part of the benchmark
    // T-602: code that only the mod calls is missed
    @ParameterizedTest
    @CsvSource({ "T-600 helper, 107", "T-600 lambda, 105", "T-600 inherited method, 111", "T-600 static field, 101", //
            "T-601 own parameter values, 102", "T-601 own setup, 103", "T-601 own tear-down, 104", "T-601 inherited setup of the own class, 110", //
            "T-601 state's parameter values, 114", "T-601 state's setup, 115", "T-601 inherited parameter values, 112", "T-601 inherited setup, 113", //
            "T-602 callback, 117", "T-602 inherited callback, 116", "T-602 callback of a constructor reference, 119" })
    public void t600_t601_t602_everythingReachedCounts(String place, String number) throws Exception {
        assertNotEquals(fingerprints(SOURCE).get(FIRST), fingerprints(changed(number, "9" + number)).get(FIRST), place);
    }

    // T-601: a field's type is not part of the benchmark
    @ParameterizedTest
    @CsvSource({ "int typed, long typed", "int sharedTyped, long sharedTyped" })
    public void t601_aFieldsTypeCounts(String field, String replacement) throws Exception {
        assertNotEquals(fingerprints(SOURCE).get(FIRST), fingerprints(changed(field, replacement)).get(FIRST));
    }

    // T-603: false jumps from unrelated edits
    @Test
    public void t603_unrelatedCodeDoesNotCount() throws Exception {
        Map<String, String> before = fingerprints(SOURCE);
        String helper = "static int helper() { return 107; }";
        String moved = changed(helper, "").replace("int typed;", "static Runnable added() { return () -> {}; } static int addedField; " + helper + " int typed;");
        assertEquals(before, fingerprints(moved));
        assertEquals(before, fingerprints(changed("109", "209").replace("118", "218").replace("120", "220").replace("121", "221")));
    }

    // T-604: the mod's change is taken for the benchmark's
    @Test
    public void t604_theModsCodeDoesNotCount() throws Exception {
        assertEquals(BenchmarkCode.fingerprints(compile(SOURCE, 1)), BenchmarkCode.fingerprints(compile(SOURCE, 2)));
    }

    // T-605: recursion is not stopped
    @Test
    public void t605_methodsThatCallEachOtherEnd() throws Exception {
        assertEquals(2, fingerprints(changed("return 107;", "return unused();").replace("return 109;", "return helper();")).size());
    }

    // T-606: an empty list passes as "nothing changed"
    @Test
    public void t606_refusesAFolderWithoutBenchmarks() throws Exception {
        Path missing = dir.resolve("missing");
        assertEquals(missing + ": not a folder", assertThrows(PerfInputException.class, () -> BenchmarkCode.fingerprints(missing)).getMessage());
        Path empty = compile(changed("@Benchmark", ""), 1);
        assertEquals(empty + ": no benchmark found", assertThrows(PerfInputException.class, () -> BenchmarkCode.fingerprints(empty)).getMessage());
    }

    // T-607: two benchmarks share one line of the history
    @Test
    public void t607_refusesASharedOrMissingId() {
        String shared = assertThrows(IllegalArgumentException.class, () -> fingerprints(changed("b02_second", "b01_second"))).getMessage();
        assertTrue(shared.contains(FIRST) && shared.contains("b01_second") && shared.endsWith("the same ID"), shared);
        assertEquals("sample.SampleBenchmark.second does not start with an ID such as b03_",
                assertThrows(IllegalArgumentException.class, () -> fingerprints(changed("b02_second", "second"))).getMessage());
    }
}
