package io.github.foursource.scoreline.tools.perf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static io.github.foursource.scoreline.tools.perf.TestRuns.*;
import static org.junit.jupiter.api.Assertions.*;

public class BenchmarkChangeTest {
    private static String resource(String name) throws IOException {
        try (InputStream stream = BenchmarkChangeTest.class.getResourceAsStream(name)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> order(PerformanceHistory history) {
        return BenchmarkChange.worstFirst(history).stream().map(BenchmarkChange::key).toList();
    }

    // T-637: the summary and the page disagree
    @Test
    public void t637_calculatesTheSharedExample() throws Exception {
        List<BenchmarkChange> changes = BenchmarkChange.worstFirst(PerformanceHistory.fromJson(resource("example-history.json")));
        JsonArray expected = JsonParser.parseString(resource("example-changes.json")).getAsJsonArray();
        assertEquals(expected.size(), changes.size());
        for (int i = 0; i < changes.size(); i++) {
            JsonObject row = expected.get(i).getAsJsonObject();
            BenchmarkChange change = changes.get(i);
            assertEquals(row.get("key").getAsString(), change.key());
            assertEquals(row.get("time").getAsDouble(), change.timeRatio(), 1e-9, change.key());
            if (row.has("memory")) {
                assertEquals(row.get("memory").getAsDouble(), change.memoryRatio(), 1e-9, change.key());
            }
            else {
                assertTrue(Double.isNaN(change.memoryRatio()), change.key());
                assertEquals(row.get("memoryBytes").getAsDouble(), change.memoryDifference(), 1e-9, change.key());
            }
        }
    }

    // T-638: sorted by the sum, or by the time only
    @Test
    public void t638_sortsByTheWorseOfTimeAndMemory() {
        assertEquals(List.of("b02", "b03", "b01"), order(changedTo(new double[] { 100, 110 }, new double[] { 120, 50 }, new double[] { 60, 115 })));
    }

    // T-637: the difference is taken the wrong way round
    @Test
    public void t637_theDifferenceIsInBytes() {
        assertEquals(List.of(new BenchmarkChange("b01", 2, 0.5, -50)), BenchmarkChange.worstFirst(changedTo(new double[] { 200, 50 })));
    }

    // T-639: a tiny object at the top, or a real one at the end
    @Test
    public void t639_memoryFromZeroCountsFromEightBytes() {
        Measurement[] lines = { line("b01", side(100, 0, "A"), side(100, 7, "A")), line("b02", side(100, 100, "A"), side(900, 100, "A")), line("b03", side(100, 0, "A"), side(100, 8, "A")),
                line("b04", side(100, 100, "A"), side(101, 100, "A")), line("b05", side(100, 1, "A"), side(100, 3, "A")) };
        PerformanceRun run = run("v1", "b", lines);
        assertEquals(List.of("b03", "b02", "b05", "b04", "b01"), order(PerformanceHistory.start(run, commit("a"), DAY).withRelease(run, "v2", DAY)));
    }
}
