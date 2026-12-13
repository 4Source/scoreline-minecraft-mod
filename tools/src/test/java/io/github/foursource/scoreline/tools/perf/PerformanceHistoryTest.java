package io.github.foursource.scoreline.tools.perf;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static io.github.foursource.scoreline.tools.perf.TestRuns.*;
import static org.junit.jupiter.api.Assertions.*;

public class PerformanceHistoryTest {
    private static final double EXACT = 1e-9;

    /** A history whose only point is v1 at commit a, with b01 at 100 ns. */
    private static PerformanceHistory startedAtV1() {
        return PerformanceHistory.start(run("v1", "b", line("b01", side(100, 100, "A"), null)), commit("a"), DAY);
    }

    /** A run in which b01 takes twice the time. */
    private static PerformanceRun doubled(String baseline, String commitLetter) {
        return run(baseline, commitLetter, line("b01", side(1, 100, "A"), side(2, 100, "A")));
    }

    private static double lastTime(PerformanceHistory history) {
        return history.points().getLast().values().get("b01").time();
    }

    // T-627: the old version's benchmarks are lost, or an ended line continues
    @Test
    public void t627_startsWithTheOldVersion() {
        PerformanceRun run = run("v1", "b", line("b01", side(100, 10, "A"), side(200, 20, "A")), line("b02", side(5, 6, "A"), null), line("b03", null, side(7, 8, "A")));
        PerformanceHistory started = PerformanceHistory.start(run, commit("a"), DAY);
        assertEquals(List.of(new HistoryPoint(HistoryPoint.Kind.RELEASE, "v1", commit("a"), "", DAY, Map.of("b01", PointValue.first(side(100, 10, "A")), "b02", PointValue.first(side(5, 6, "A"))))),
                started.points());
        assertEquals(Set.of("b01", "b02"), started.benchmarks().keySet());

        PerformanceHistory next = started.withRelease(run, "v2", DAY.plusDays(1));
        HistoryPoint release = next.points().getLast();
        assertEquals(Set.of("b01", "b03"), release.values().keySet());
        assertEquals("v2", release.name());
        assertEquals("v1", release.comparedWith());
        assertEquals(HistoryPoint.Kind.RELEASE, release.kind());
        assertEquals(DAY.plusDays(1), release.date());
        assertEquals(List.of("b01", "b02", "b03"), List.copyOf(next.benchmarks().keySet()));
    }

    // T-628: the nightly runs' noise gets into the release's line
    @Test
    public void t628_releasesBuildOnReleases() {
        PerformanceHistory history = startedAtV1().withNightly(doubled(commit("a"), "b"), DAY).withNightly(doubled(commit("b"), "c"), DAY);
        assertEquals(400, lastTime(history), EXACT);
        assertEquals(HistoryPoint.Kind.NIGHTLY, history.points().getLast().kind());
        assertEquals("", history.points().getLast().name());
        assertEquals(commit("b"), history.points().getLast().comparedWith());
        assertEquals(200, lastTime(history.withRelease(doubled("v1", "c"), "v2", DAY)), EXACT);
    }

    // T-629: the first match is taken, so the noise is never reset; a change is lost without a word
    @Test
    public void t629_aNightlyRunBuildsOnTheNewestPointOfItsBaseline() {
        PerformanceHistory history = startedAtV1().withNightly(doubled(commit("a"), "b"), DAY).withNightly(doubled(commit("b"), "c"), DAY).withRelease(doubled("v1", "c"), "v2", DAY);
        assertEquals(400, lastTime(history.withNightly(doubled(commit("c"), "d"), DAY)), EXACT);
        assertEquals("the run was measured against " + commit("9") + ", which is no point of the history",
                assertThrows(IllegalArgumentException.class, () -> history.withNightly(doubled(commit("9"), "d"), DAY)).getMessage());
    }

    // T-630: an old run file is added as a new release
    @Test
    public void t630_refusesARunAgainstAnotherRelease() {
        PerformanceHistory history = startedAtV1().withRelease(doubled("v1", "b"), "v2", DAY);
        assertEquals("v3 was measured against v1, but the newest release in the history is v2",
                assertThrows(IllegalArgumentException.class, () -> history.withRelease(doubled("v1", "c"), "v3", DAY)).getMessage());
        PerformanceHistory empty = new PerformanceHistory(Map.of(), List.of());
        assertEquals("v3 was measured against v1, but the newest release in the history is missing",
                assertThrows(IllegalArgumentException.class, () -> empty.withRelease(doubled("v1", "c"), "v3", DAY)).getMessage());
    }

    // T-631: a repeated workflow doubles a point
    @Test
    public void t631_addsAPointOnlyOnce() {
        PerformanceHistory history = startedAtV1().withRelease(doubled("v1", "b"), "v2", DAY);
        assertSame(history, history.withRelease(doubled("v1", "b"), "v2", DAY));
        PerformanceHistory nightly = history.withNightly(doubled(commit("b"), "c"), DAY);
        assertSame(nightly, nightly.withNightly(doubled(commit("b"), "c"), DAY));
        // The commit of a release has no nightly run yet
        assertEquals(3, history.withNightly(doubled(commit("a"), "b"), DAY).points().size());
    }

    // T-632: it starts at the old version's time, or the run fails
    @Test
    public void t632_anUnknownBenchmarkStartsAsMeasured() {
        PerformanceRun run = run("v1", "b", line("b09", side(10, 10, "A"), side(30, 40, "A")));
        assertEquals(PointValue.first(side(30, 40, "A")), startedAtV1().withRelease(run, "v2", DAY).points().getLast().values().get("b09"));
    }

    // T-656: a benchmark that is new since the last release starts again at the release
    @Test
    public void t656_aNewBenchmarkContinuesFromItsNightlyRun() {
        PerformanceHistory history = startedAtV1().withNightly(run(commit("a"), "b", line("b09", null, side(500, 10, "A"))), DAY).withRelease(run("v1", "c", line("b09", null, side(700, 10, "A"))),
                "v2", DAY);
        assertEquals(new PointValue(500, 500, 700, "A", 10, 10, "A"), history.points().getLast().values().get("b09"));
    }

    // T-656: the base point has the benchmark, but the run's baseline does not, and the run fails
    @Test
    public void t656_aBenchmarkMissingInTheBaselineContinuesToo() {
        PerformanceHistory history = startedAtV1().withRelease(run("v1", "b", line("b01", null, side(700, 100, "A"))), "v2", DAY);
        assertEquals(100, lastTime(history));
    }

    // T-622: a jump is taken for a change of the mod
    @Test
    public void t622_aRunWithOwnBenchmarksJumps() {
        PerformanceRun run = own(run("v1", "b", line("b01", side(1, 100, "A"), side(2, 100, "B"))));
        PointValue value = startedAtV1().withRelease(run, "v2", DAY).points().getLast().values().get("b01");
        assertEquals(200, value.time(), EXACT);
        assertEquals(100, value.steadyTime(), EXACT);
    }

    // T-658: merges between measuring and tagging are never measured
    @Test
    public void t658_aReleaseHasTheMeasuredCommit() {
        assertEquals(commit("b"), startedAtV1().withRelease(doubled("v1", "b"), "v2", DAY).points().getLast().commit());
    }

    // T-633: the list shows a class that no longer exists
    @Test
    public void t633_takesTheNamesFromTheNewestRun() {
        BenchmarkVariant moved = new BenchmarkVariant(new BenchmarkName("b01", "moved", "Moved", "server"), "");
        PerformanceRun run = new PerformanceRun("v1", commit("b"), false, List.of(new Measurement(moved, side(1, 100, "A"), side(2, 100, "A"))));
        PerformanceHistory history = startedAtV1().withRelease(run, "v2", DAY);
        assertEquals(Map.of("b01", moved), history.benchmarks());
        assertEquals(200, lastTime(history), EXACT);
    }

    // T-634: a left-out value is read as 0; the file grows by half
    @Test
    public void t634_aFileKeepsTheHistory() {
        PerformanceHistory history = PerformanceHistory.start(run("v1", "b", line("b01", side(100, 100, "A"), null), line("b02[players=50]", side(5, 6, "A"), null)), commit("a"), DAY)
                .withRelease(own(run("v1", "b", line("b01", side(1, 100, "A"), side(2, 300, "B")))), "v2", DAY)
                .withNightly(run(commit("b"), "c", line("b01", side(2, 300, "C"), side(3, 300, "C"))), DAY);
        assertEquals(history, PerformanceHistory.fromJson(history.toJson()));

        String json = history.toJson();
        assertTrue(json.contains("""
                "b01":{"id":"b01","name":"name of b01","class":"Sample","package":"client","parameters":"","area":"Client"}"""), json);
        assertTrue(json.contains("""
                {"kind":"release","name":"v1","commit":"%s","comparedWith":"","date":"2026-12-13","values":{"b01":{"time":100,"measuredTime":100,"memory":100,"code":"A"},""".formatted(commit("a"))),
                json);
        assertTrue(json.contains("""
                "b01":{"time":200,"steadyTime":100,"measuredTime":2,"memory":300,"steadyMemory":100,"code":"B"}"""), json);
        assertTrue(json.contains("""
                "kind":"nightly\""""), json);
        assertTrue(json.contains("""
                "timeCode":"B","memory":300,"steadyMemory":100,"code":"C"}"""), json);
    }

    // T-635: a damaged file is replaced by an empty history
    @ParameterizedTest
    @ValueSource(strings = { "", "{", "{\"format\":2,\"benchmarks\":{},\"points\":[]}", "{\"format\":1}" })
    public void t635_refusesABrokenFile(String json) {
        assertThrows(IllegalArgumentException.class, () -> PerformanceHistory.fromJson(json));
    }
}
