package io.github.foursource.scoreline.client.tabview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

import io.github.foursource.scoreline.client.BenchmarkServerConnection;
import io.github.foursource.scoreline.client.ClientStats;
import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.StatColumn;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;

/**
 * One frame of the TAB list as {@code TabView} decides it, without drawing: the frame is reported to the client, the players are sorted, every cell is looked up and formatted, the layout is computed,
 * and the scroll offsets and heart blinking of the shown rows are worked out.
 * <p>
 * The game's font is not available here, so a text's width is its length times {@link #CHAR_WIDTH}; the view measures with the font instead, which is drawing code and not measured. Header names and
 * objective numbers come from Minecraft's language and number formats in the game, so they are prepared in setup.
 */
@State(Scope.Thread)
public class TabViewFrameBenchmark {
    /** About 60 frames per second. */
    private static final long FRAME_MILLIS = 16;
    /** Milliseconds per HUD tick (20 ticks per second), for {@link HealthBlink}. */
    private static final long TICK_MILLIS = 50;
    /** The average width of a character in the game's font, standing in for measuring with the font. */
    private static final int CHAR_WIDTH = 6;
    /** What a cell without a value shows; one constant, as the view must use, not a new string per cell. */
    private static final String MISSING = "–";
    /** Vanilla's fixed width of the hearts. */
    private static final int HEARTS_WIDTH = 90;
    /** The highest health a player has, in half hearts. */
    private static final int FULL_HEALTH = 20;
    private static final int SCREEN_HEIGHT = 240;
    private static final int HEADER_HEIGHT = 18;
    private static final int FOOTER_HEIGHT = 9;
    private static final LayoutMetrics METRICS = new LayoutMetrics(48, 48, 24);

    /** One listed player and what the game would supply for it each frame: its name's width and its objective score (a number, or the health in half hearts). */
    private record Row(ListedPlayer player, int nameWidth, int index) {}

    /** What one frame reads and what the view keeps between frames. */
    abstract static class Frame {
        ScorelineClient client;
        VanillaTabListOrder order;
        /** The listed players in the order the client's player list holds them, which is not the sorted order. */
        List<Row> rows;
        /** The width of each stat column's header name, as {@code Component.translatable} would give it. */
        List<Integer> headerWidths;
        int screenWidth;
        /** Whether the list's objective is health (hearts) rather than a number. */
        boolean isHealth;
        /** Per row index: the number objective's score as text, or null for health. */
        String[] scoreTexts;
        /** Per row index: the current health, for a health objective. */
        int[] health;
        /** The view's heart state per player while the list stays open. */
        final Map<UUID, HealthBlink> blinks = new HashMap<>();
        long nowMillis;
        /** The first player shown, kept from the last frame's layout. */
        int firstPlayer;

        /**
         * Builds the players and the client's stats.
         *
         * @param players how many players are listed
         * @param nameWidth the widest name; the others are up to 9 px narrower
         * @param hasEveryValue false: every second player has no values, so its cells show {@link #MISSING}
         */
        void setUp(int players, int screenWidth, int nameWidth, boolean isHealth, List<Integer> headerWidths, boolean hasEveryValue) {
            this.screenWidth = screenWidth;
            this.isHealth = isHealth;
            this.headerWidths = headerWidths;
            order = new VanillaTabListOrder();
            client = new ScorelineClient(new BenchmarkServerConnection());
            // Without a hello the client drops the response and the view shows no stat columns
            client.onHello(HelloPayload.current());

            rows = new ArrayList<>(players);
            scoreTexts = new String[players];
            health = new int[players];
            List<PlayerStats> stats = new ArrayList<>(players);
            for (int i = 0; i < players; i++) {
                // Names count down and teams alternate, so the sort has real work to do
                String team = i % 3 == 0 ? "" : "team" + i % 3;
                ListedPlayer player = new ListedPlayer(new UUID(0, i), 0, i % 10 == 9, team, "player" + (players - i));
                rows.add(new Row(player, nameWidth - i % 10, i));
                scoreTexts[i] = isHealth ? null : Integer.toString(1_000 + 37 * i);
                health[i] = FULL_HEALTH;
                if (hasEveryValue || i % 2 == 0) {
                    // About an hour of playtime, which formats as "1.00 h", and a few deaths
                    stats.add(new PlayerStats(player.id(), List.of(72_000L + i, (long) i)));
                }
            }
            client.onStatsResponse(new StatsResponsePayload(List.of(Protocol.PLAY_TIME, Protocol.DEATHS), stats));
        }
    }

    /** B-03: a common GUI size, a number objective, every player with values and headers that fit; nothing changes between frames. */
    @State(Scope.Thread)
    public static class Typical extends Frame {
        @Param({ "1", "20", "50" })
        public int players;

        @Setup
        public void setUp() {
            setUp(players, 427, 40, false, List.of(40, 30), true);
        }
    }

    /** B-04: the narrowest GUI, long names, hearts that blink for every player, a header wider than its column and every second player without values. */
    @State(Scope.Thread)
    public static class Worst extends Frame {
        @Setup
        public void setUp() {
            setUp(50, 320, 200, true, List.of(120, 30), false);
            // The first frame opens the list and creates the hearts without blinking; from the second on, every drop blinks
            frame(this, null);
            TabListLayout layout = frame(this, null);
            if (layout.nameWidth() >= 200) {
                throw new IllegalStateException("the names should shrink");
            }
            if (headerWidths.getFirst() <= layout.statWidths().getFirst()) {
                throw new IllegalStateException("the first header should be wider than its column, so it scrolls");
            }
            long tick = nowMillis / TICK_MILLIS;
            for (HealthBlink blink : blinks.values()) {
                // The overlay is on for 3 ticks in every 6, so a blinking player shows it at some tick of the next 6
                boolean isOnSoon = false;
                for (long t = tick; t < tick + 6; t++) {
                    isOnSoon |= blink.isBlinking(t);
                }
                if (!isOnSoon) {
                    throw new IllegalStateException("every player's hearts should blink");
                }
            }
        }
    }

    // B-03: per-frame work that grows faster than the players (a sort or lookup per cell), or objects per player beyond the formatted strings
    @Benchmark
    public TabListLayout b03_typicalFrame(Typical frame, Blackhole blackhole) {
        return frame(frame, blackhole);
    }

    // B-04: blinking or scroll state recomputed from scratch per player, or a new "–" string per missing cell
    @Benchmark
    public TabListLayout b04_worstFrame(Worst frame, Blackhole blackhole) {
        return frame(frame, blackhole);
    }

    /**
     * One frame's decisions, in the view's order.
     *
     * @param blackhole takes every formatted cell, offset and blink state, so the JIT cannot drop them; null in setup
     */
    private static TabListLayout frame(Frame frame, Blackhole blackhole) {
        frame.nowMillis += FRAME_MILLIS;
        long tick = frame.nowMillis / TICK_MILLIS;

        // 1. Report the frame; the hearts start afresh when the list opens
        if (frame.client.onTabViewDrawn()) {
            frame.blinks.clear();
        }

        // 2. Sort; the view builds a new list each frame from the client's player list.
        // A lambda that calls compare, not sort(order), so BenchmarkRuleTest sees the call: List.sort is outside Scoreline
        List<Row> sorted = new ArrayList<>(frame.rows);
        sorted.sort((a, b) -> frame.order.compare(a.player(), b.player()));

        // 3. Measure every row: objective and every stat cell
        List<StatColumn> columns = frame.client.statColumns();
        ClientStats stats = frame.client.getStats();
        List<RowWidths> widths = new ArrayList<>(sorted.size());
        for (Row row : sorted) {
            int objectiveWidth;
            if (frame.isHealth) {
                objectiveWidth = HEARTS_WIDTH;
                updateHealth(frame, row, tick);
            }
            else {
                objectiveWidth = width(frame.scoreTexts[row.index()]);
            }
            List<Integer> valueWidths = new ArrayList<>(columns.size());
            for (StatColumn column : columns) {
                OptionalLong value = stats.value(row.player().id(), column.statId());
                String text = value.isPresent() ? column.format().format(value.getAsLong()) : MISSING;
                consume(blackhole, text);
                valueWidths.add(width(text));
            }
            widths.add(new RowWidths(row.nameWidth(), objectiveWidth, valueWidths));
        }

        // 4. Layout, then the scroll of the frame and what each shown row needs for drawing
        List<Integer> headerWidths = columns.isEmpty() ? List.of() : frame.headerWidths;
        TabListLayout layout = TabListLayout.compute(new LayoutInput(frame.screenWidth, SCREEN_HEIGHT, HEADER_HEIGHT, FOOTER_HEIGHT, true, widths, headerWidths, METRICS, frame.firstPlayer));
        frame.firstPlayer = layout.firstPlayer();
        List<Row> shown = sorted.subList(layout.firstPlayer(), layout.firstPlayer() + layout.shownPlayers());

        int maxOverflow = 0;
        for (int c = 0; c < layout.statWidths().size(); c++) {
            maxOverflow = Math.max(maxOverflow, headerWidths.get(c) - layout.statWidths().get(c));
        }
        if (!frame.isHealth) {
            for (Row row : shown) {
                maxOverflow = Math.max(maxOverflow, width(frame.scoreTexts[row.index()]) - layout.objectiveWidth());
            }
        }
        TextScroll scroll = new TextScroll(maxOverflow, frame.nowMillis);

        // 5. The positions the view draws at: the background's width, each header, and per shown row its parts
        consume(blackhole, layout.slotWidth());
        for (int c = 0; c < layout.statWidths().size(); c++) {
            consume(blackhole, layout.statLeft(c) - scroll.offset(headerWidths.get(c) - layout.statWidths().get(c)));
        }
        for (int r = 0; r < shown.size(); r++) {
            Row row = shown.get(r);
            consume(blackhole, layout.rowTop(r));
            consume(blackhole, layout.nameLeft() - scroll.offset(row.nameWidth() - layout.nameWidth()));
            consume(blackhole, layout.objectiveLeft());
            for (int c = 0; c < layout.statWidths().size(); c++) {
                consume(blackhole, layout.statLeft(c) + layout.statWidths().get(c));
            }
            consume(blackhole, layout.pingLeft());
            if (frame.isHealth) {
                HealthBlink blink = frame.blinks.get(row.player().id());
                consume(blackhole, blink.displayedValue());
                consume(blackhole, blink.isBlinking(tick));
            }
            else {
                consume(blackhole, scroll.offset(width(frame.scoreTexts[row.index()]) - layout.objectiveWidth()));
            }
        }
        consume(blackhole, layout.footerTop());
        return layout;
    }

    /**
     * The game's side of a health objective: every player loses half a heart each frame, back to full after the last one. Then the view's side: a new {@link HealthBlink} when the list opens, an
     * update otherwise.
     */
    private static void updateHealth(Frame frame, Row row, long tick) {
        int index = row.index();
        frame.health[index] = frame.health[index] > 1 ? frame.health[index] - 1 : FULL_HEALTH;
        UUID id = row.player().id();
        HealthBlink blink = frame.blinks.get(id);
        if (blink == null) {
            // get and put rather than computeIfAbsent: its capturing lambda would add an object per player and frame
            frame.blinks.put(id, new HealthBlink(frame.health[index]));
        }
        else {
            blink.update(frame.health[index], tick);
        }
    }

    private static int width(String text) {
        return text.length() * CHAR_WIDTH;
    }

    // One overload per type, so an int or boolean is not boxed: a box per cell would show up as allocation the view does not have

    private static void consume(Blackhole blackhole, Object value) {
        if (blackhole != null) {
            blackhole.consume(value);
        }
    }

    private static void consume(Blackhole blackhole, int value) {
        if (blackhole != null) {
            blackhole.consume(value);
        }
    }

    private static void consume(Blackhole blackhole, boolean value) {
        if (blackhole != null) {
            blackhole.consume(value);
        }
    }
}
