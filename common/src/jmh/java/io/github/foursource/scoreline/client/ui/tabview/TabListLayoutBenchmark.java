package io.github.foursource.scoreline.client.ui.tabview;

import java.util.ArrayList;
import java.util.List;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * The layout of the TAB list, which the view computes every frame while the list is shown: 50 players and two stat columns. One case fits the screen as it is; the other is the narrowest screen with
 * long names, where every shrink step and the give-back run.
 */
@State(Scope.Thread)
public class TabListLayoutBenchmark {
    private static final int PLAYERS = 50;
    /** Halfway down: 20 of the {@link #PLAYERS} fit, so the list scrolls up to row 30. */
    private static final int SCROLLED_TO = 15;
    private static final LayoutMetrics METRICS = new LayoutMetrics(48, 48, 24);
    private static final List<Integer> HEADER_WIDTHS = List.of(55, 30);

    /** A common GUI size (427 × 240) with short names: nothing shrinks. */
    LayoutInput fits;

    /** The narrowest GUI (320 × 240) with long names and an objective, scrolled halfway: names shrink, stat columns narrow and one is left out, then room is given back. */
    LayoutInput shrinks;

    @Setup
    public void setUp() {
        fits = new LayoutInput(427, 240, 18, 9, true, rows(40, 0, 30), HEADER_WIDTHS, 0, METRICS, 0);
        shrinks = new LayoutInput(320, 240, 18, 9, true, rows(200, 60, 70), HEADER_WIDTHS, 0, METRICS, SCROLLED_TO);
        TabListLayout shrunk = TabListLayout.compute(shrinks);
        if (shrunk.statWidths().size() != 1) {
            throw new IllegalStateException("the narrow case should leave out one stat column");
        }
        if (!shrunk.hasScrollBar() || shrunk.firstPlayer() != SCROLLED_TO) {
            throw new IllegalStateException("the narrow case should be scrolled to row " + SCROLLED_TO + ": " + shrunk);
        }
    }

    /** {@link #PLAYERS} rows whose widths differ a little, as real names and values do; the widest of each is the given one. */
    private static List<RowWidths> rows(int widestName, int objectiveWidth, int widestValue) {
        List<RowWidths> rows = new ArrayList<>(PLAYERS);
        for (int i = 0; i < PLAYERS; i++) {
            int shorter = i % 10;
            rows.add(new RowWidths(widestName - shorter, objectiveWidth, List.of(widestValue - shorter, widestValue - shorter)));
        }
        return List.copyOf(rows);
    }

    @Benchmark
    public TabListLayout b01_computeFitting() {
        return TabListLayout.compute(fits);
    }

    @Benchmark
    public TabListLayout b02_computeShrinking() {
        return TabListLayout.compute(shrinks);
    }
}
