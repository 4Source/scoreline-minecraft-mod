package io.github.foursource.scoreline.client.ui.tabview;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.client.BenchmarkServerConnection;
import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.StatValueFormatter;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.client.ui.text.StatCatalog;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.client.ui.text.StatFormatters;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import io.github.foursource.scoreline.server.ServerSettings;

import net.minecraft.SharedConstants;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.resources.language.FormattedBidiReorder;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * One frame of the TAB list as {@code TabView} draws it: the input is built as the reader builds it, then {@link TabListState#decideFrame} decides the frame and {@link TabListPainter#paint} paints it
 * on a canvas that only hands every call to the {@link Blackhole}.
 * <p>
 * The texts are the game's: {@link GameTexts} makes them, as in the game, from Minecraft's components, with the visual order of the client's languages and Minecraft's {@link StringSplitter} measuring
 * them. Only the glyphs' widths are not the font's: every character is {@link #CHAR_WIDTH} wide. Reading the game and drawing with it are drawing code and not measured, but what the reader creates
 * per frame (the player entries, their measured names and numbers, the colours) is created here too. The columns come from the game's {@link StatCatalog}, as in the game: six of them, two general
 * stats with a time and a distance, a block's and a mob's stat, in the default header style, so one header has an icon. Where a frame needs the formats only other mods' stats have, two of the columns
 * get them in place of their own. The worst frame's three formatted columns are stats of another mod instead, which the catalog has from the server's hello and names by their fallbacks, as a client
 * without that mod does.
 */
@State(Scope.Thread)
public class TabViewFrameBenchmark {
    /** About 60 frames per second. */
    private static final long FRAME_MILLIS = 16;
    /** Milliseconds per HUD tick (20 ticks per second). */
    private static final long TICK_MILLIS = 50;
    /** The average width of a character in the game's font, standing in for measuring with the font. */
    private static final int CHAR_WIDTH = 6;
    /** The highest health a player has, in half hearts. */
    private static final int FULL_HEALTH = 20;
    /** How often a dropping player's health drops, in ticks: one blink cycle, so its hearts blink in half the ticks. */
    private static final long DROP_EVERY_TICKS = 6;
    private static final int SCREEN_HEIGHT = 240;
    private static final int SPACE_WIDTH = 4;
    private static final LayoutMetrics METRICS = new LayoutMetrics(48, 48, 24);
    /** Two lines of server header and one of footer, as a typical server sends them. */
    private static final List<Component> SERVER_HEADER = List.of(Component.literal("Welcome to the server"), Component.literal("play.example.net"));
    private static final List<Component> SERVER_FOOTER = List.of(Component.literal("Have fun"));
    /** The six columns: play time, deaths, walk distance, jumps, diamond ore mined (with an icon) and zombies killed (without one). */
    private static final List<String> SIX_STAT_IDS = List.of("minecraft.custom:minecraft.play_time", "minecraft.custom:minecraft.deaths", "minecraft.custom:minecraft.walk_one_cm",
            "minecraft.custom:minecraft.jump", "minecraft.mined:minecraft.diamond_ore", "minecraft.killed:minecraft.zombie");
    /** The unit of other mods' stats with a unit: "12 coins". */
    private static final ValueFormat COINS = new ValueFormat(Form.NUMBER, 0, new StatText("examplemod.unit.coins", "%s coins"));
    /** The format of other mods' stats with decimals: "1,234.56". */
    private static final ValueFormat TWO_DECIMALS = new ValueFormat(Form.DECIMALS, 2, null);
    /** The formats of other mods' stats: the deaths with a unit and the walk distance with decimals. With the play time, three columns then have a format of their own. */
    private static final Map<String, ValueFormat> MOD_FORMATS = Map.of("minecraft.custom:minecraft.deaths", COINS, "minecraft.custom:minecraft.walk_one_cm", TWO_DECIMALS);
    /**
     * The three formatted columns as stats of another mod, which the server describes in its hello: a time with a name, a number with a unit, a name and a type, and decimals with a name. The client
     * has no translation of their keys, so every header is made from the fallbacks.
     */
    private static final List<StatDescription> MOD_STATS = List.of(
            new StatDescription(Identifier.parse("examplemod:time_online"), StatKind.COUNTER, new StatText("stat.examplemod.time_online", "Time Online"), null, ValueFormat.of(Form.TIME), null, null),
            new StatDescription(Identifier.parse("examplemod:balance"), StatKind.GAUGE, new StatText("stat.examplemod.balance", "Balance"), new StatText("stat_type.examplemod.money", "Money"), COINS,
                    null, null),
            new StatDescription(Identifier.parse("examplemod:distance"), StatKind.COUNTER, new StatText("stat.examplemod.distance", "Distance Travelled"), null, TWO_DECIMALS, null, null));
    /** The worst frame's six columns: the other mod's three in place of play time, deaths and walk distance, then Minecraft's jumps, diamond ore mined and zombies killed. */
    private static final List<String> WORST_STAT_IDS = List.of("examplemod:time_online", "examplemod:balance", "examplemod:distance", "minecraft.custom:minecraft.jump",
            "minecraft.mined:minecraft.diamond_ore", "minecraft.killed:minecraft.zombie");

    /** One listed player and what the game supplies for it each frame; the profile name is also the display name. */
    private record Row(UUID id, int tabListOrder, boolean isSpectator, String teamName, String profileName, int latencyMillis) {}

    /** What one frame reads, and the state that the game and the view keep between frames. */
    abstract static class Frame {
        TabListState state;
        /** Minecraft's measuring of a text, with a font whose characters are all equally wide. */
        private final StringSplitter splitter = new StringSplitter((codepoint, style) -> CHAR_WIDTH);
        final GameTexts texts = new GameTexts(text -> Mth.ceil(splitter.stringWidth(text)));
        final BlackholeCanvas canvas = new BlackholeCanvas();
        /** The listed players in the order the client's player list holds them, which is not the sorted order. */
        List<Row> rows;
        int screenWidth;
        ObjectiveKind objectiveKind;
        /** The objective's display name, which the reader makes and measures once per frame. */
        String objectiveHeading;
        /** Per row: the number objective's score as text, or null for health. */
        String[] scoreTexts;
        /** Per row: the current health, for a health objective. */
        int[] health;
        long nowMillis;
        /** The last tick in which the dropping players lost health. */
        long lastDropTick = -1;

        /**
         * Builds the players, the client's stats and the view's state.
         *
         * @param players how many players are listed
         * @param screenWidth the GUI-scaled width of the screen the list is centred in
         * @param namePrefix the start of every player's name, which is followed by a number
         * @param objectiveKind how the objective's column shows its values
         * @param objectiveHeading the objective's display name, the heading of its column
         * @param hasEveryValue false: every second player has no values, so its cells show {@link TabListState#MISSING}
         * @param statIds the six columns' stat IDs
         * @param modStats the other mods' stats the server's hello describes; empty for a server without them
         * @param formats the formats that replace a column's own, by stat ID; empty to keep each column's own format
         */
        void setUp(int players, int screenWidth, String namePrefix, ObjectiveKind objectiveKind, String objectiveHeading, boolean hasEveryValue, List<String> statIds, List<StatDescription> modStats,
                Map<String, ValueFormat> formats) {
            this.screenWidth = screenWidth;
            this.objectiveKind = objectiveKind;
            this.objectiveHeading = objectiveHeading;
            // The catalog reads the stats from vanilla's registries, which the bootstrap fills
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            Language.inject(new BenchmarkLanguage());
            StatCatalog catalog = new StatCatalog(warning -> {
                throw new IllegalStateException("unexpected catalog warning: " + warning);
            }, () -> {
                // The state is made after the hello, so it has nothing to forget
            }, id -> Optional.empty());
            ClientSettings settings = defaultSettings();
            settings.set(ClientSettings.STAT_COLUMNS, statIds);
            settings.set(ClientSettings.HEADER_STYLE, ColumnHeaderStyle.ICON_NAME_AND_TYPE);
            ScorelineClient client = new ScorelineClient(new BenchmarkServerConnection(), settings);
            // Without a hello the client drops the response and the view shows no stat columns; the loader passes it to the catalog too
            HelloPayload hello = new HelloPayload(Protocol.VERSION, ServerSettings.REFRESH_INTERVAL.defaultValue(), List.of(), modStats);
            client.onHello(hello);
            catalog.onHello(hello);
            // The decimal format, vanilla's, so the frames stay those measured before the setting existed and still pair up with older versions
            settings.set(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL);
            // The units as the game looks them up: this client has no translation of the mod's key, so it takes the server's text
            StatFormatters formatters = new StatFormatters(settings, text -> Language.getInstance().getOrDefault(text.key(), text.fallback()));
            checkFormatters(formatters, statIds.stream().map(statId -> formats.getOrDefault(statId, catalog.lookUp(statId).orElseThrow().format())).toList());
            state = new TabListState(client, settings, statId -> catalog.lookUp(statId).map(column -> withFormat(column, formats.getOrDefault(statId, column.format()))), formatters,
                    TabListOrder.VANILLA);

            rows = new ArrayList<>(players);
            scoreTexts = new String[players];
            health = new int[players];
            List<PlayerStats> stats = new ArrayList<>(players);
            for (int i = 0; i < players; i++) {
                // Names count down and teams alternate, so the sort has real work to do
                String team = i % 3 == 0 ? "" : "team" + i % 3;
                UUID id = new UUID(0, i);
                // Latencies across every ping sprite
                rows.add(new Row(id, 0, i % 10 == 9, team, namePrefix + (players - i), i * 97 % 1_200));
                scoreTexts[i] = objectiveKind == ObjectiveKind.INTEGER ? Integer.toString(1_000 + 37 * i) : null;
                health[i] = FULL_HEALTH;
                if (hasEveryValue || i % 2 == 0) {
                    // About an hour of playtime, which formats as "1.00 h", a few deaths, about a kilometre walked ("1.23 km"), a few hundred jumps, a few ores and zombies
                    stats.add(new PlayerStats(id, List.of(72_000L + i, (long) i, 123_456L + i, 500L + i, (long) i, 3L * i)));
                }
            }
            client.onStatsResponse(new StatsResponsePayload(statIds, stats));
        }

        /**
         * Checks that each different format of the columns has a formatter of its own, so a frame with the formats of other mods really writes four kinds of text.
         *
         * @param formatters the formatters the view asks
         * @param formats the formats of the six columns, in order
         */
        private static void checkFormatters(StatFormatters formatters, List<ValueFormat> formats) {
            Set<StatValueFormatter> different = Collections.newSetFromMap(new IdentityHashMap<>());
            formats.forEach(format -> different.add(formatters.formatterFor(format)));
            if (different.size() != new HashSet<>(formats).size()) {
                throw new IllegalStateException("every format should have its own formatter: " + different);
            }
        }

        /**
         * Gives a column another format.
         *
         * @param column the column
         * @param format how its values are written instead
         * @return the column with the format
         */
        private static StatColumn withFormat(StatColumn column, ValueFormat format) {
            return new StatColumn(column.statId(), column.name(), column.type(), column.iconItemId(), format, column.modId(), column.objectModId());
        }

        /** Checks that the GUI is wide enough for all six columns and that the block's stat has its icon. */
        void checkAllColumnsShown() {
            TabListFrame<FormattedCharSequence> first = frame(this);
            if (first.layout().statWidths().size() != SIX_STAT_IDS.size()) {
                throw new IllegalStateException("all six columns should be shown: " + first.layout().statWidths());
            }
            if (!first.headerIcons().contains("minecraft:diamond_ore")) {
                throw new IllegalStateException("the diamond ore column should have its icon: " + first.headerIcons());
            }
        }

        /** The server's lines, measured anew each frame, as the reader wraps and measures them. */
        List<MeasuredText<FormattedCharSequence>> measured(List<Component> lines) {
            List<MeasuredText<FormattedCharSequence>> measured = new ArrayList<>(lines.size());
            for (Component line : lines) {
                measured.add(texts.measure(line));
            }
            return measured;
        }

        /** The game's side of a health objective: every second player loses half a heart once every {@link #DROP_EVERY_TICKS}, back to full after the last one. */
        void dropHealth(long tick) {
            if (tick % DROP_EVERY_TICKS == 0 && tick != lastDropTick) {
                lastDropTick = tick;
                for (int i = 0; i < health.length; i += 2) {
                    health[i] = health[i] > 1 ? health[i] - 1 : FULL_HEALTH;
                }
            }
        }
    }

    /** B-03: a common GUI size, a number objective with a heading, every player with values, and all six columns shown; nothing changes between frames. */
    @State(Scope.Thread)
    public static class Typical extends Frame {
        @Param({ "1", "20", "50" })
        public int players;

        @Setup
        public void setUp() {
            setUp(players, 427, "player", ObjectiveKind.INTEGER, "Kills", true, SIX_STAT_IDS, List.of(), Map.of());
            checkAllColumnsShown();
        }
    }

    /** B-41: the typical frame, but two of the columns have the formats of other mods' stats. */
    @State(Scope.Thread)
    public static class ModFormats extends Frame {
        @Param({ "1", "20", "50" })
        public int players;

        @Setup
        public void setUp() {
            setUp(players, 427, "player", ObjectiveKind.INTEGER, "Kills", true, SIX_STAT_IDS, List.of(), MOD_FORMATS);
            checkAllColumnsShown();
        }
    }

    /**
     * B-04: the narrowest GUI, 50 players scrolled halfway, so the scroll bar is drawn, long names, every tenth player a spectator, hearts that drop and blink for every second player, a heading above
     * the hearts and a stat header that are both wider than their columns, every second player without values, and columns with a unit, with decimals and with a time (a column the layout leaves out
     * still has its texts made). Those three are another mod's stats from the server's hello, named by their fallbacks, one of them with a type.
     */
    @State(Scope.Thread)
    public static class Worst extends Frame {
        /** Halfway down: 20 of the 50 players fit, so the list scrolls up to row 30. */
        private static final int SCROLLED_TO = 15;

        @Setup
        public void setUp() {
            // Names of about 200 px, as a rank prefix makes them
            setUp(50, 320, "[Administrator] the player no. ", ObjectiveKind.HEARTS, "Health of every player", false, WORST_STAT_IDS, MOD_STATS, Map.of());
            // The first frame opens the list at the top and creates the hearts without blinking; from then on it can scroll and every drop blinks
            frame(this);
            if (!state.onScroll(-SCROLLED_TO)) {
                throw new IllegalStateException("the open list should take the wheel");
            }
            TabListFrame<FormattedCharSequence> scrolled = frame(this);
            TabListLayout layout = scrolled.layout();
            if (!layout.hasScrollBar() || layout.firstPlayer() != SCROLLED_TO) {
                throw new IllegalStateException("the list should be scrolled to row " + SCROLLED_TO + ": " + layout);
            }
            if (layout.nameWidth() >= 190) {
                throw new IllegalStateException("the names should shrink");
            }
            if (layout.statWidths().isEmpty() || scrolled.headers().getFirst().width() <= layout.statWidths().getFirst()) {
                throw new IllegalStateException("the first header should be wider than its column, so it scrolls");
            }
            if (!string(scrolled.headers().get(1).text()).equals("Balance: Money")) {
                throw new IllegalStateException("the other mod's header should be made from its fallbacks: " + string(scrolled.headers().get(1).text()));
            }
            if (layout.statWidths().size() >= WORST_STAT_IDS.size()) {
                throw new IllegalStateException("the narrowest GUI should leave a column out: " + layout.statWidths());
            }
            if (!layout.hasObjectiveHeader() || ObjectiveCell.GAP + scrolled.objectiveHeader().width() <= layout.objectiveWidth()) {
                throw new IllegalStateException("the hearts' heading should be shown and wider than its column, so it scrolls");
            }
            // Over the next blink cycle and a drop, every player whose health drops shows blinking hearts in some frame
            Set<UUID> dropping = new HashSet<>();
            for (int i = 0; i < rows.size(); i += 2) {
                dropping.add(rows.get(i).id());
            }
            Set<UUID> blinked = new HashSet<>();
            long endMillis = nowMillis + 2 * DROP_EVERY_TICKS * TICK_MILLIS;
            while (nowMillis < endMillis) {
                for (FrameRow<FormattedCharSequence> row : frame(this).rows()) {
                    if (row.objective() instanceof ObjectiveCell.Hearts<FormattedCharSequence> hearts && hearts.isBlinking()) {
                        blinked.add(row.player());
                    }
                }
            }
            if (!blinked.equals(dropping)) {
                throw new IllegalStateException("exactly the players whose health drops should blink");
            }
        }
    }

    // B-03: per-frame work that grows faster than the players (a sort or lookup per cell), more objects per player than before, columns looked up per frame, an icon width computed per row, or a
    // header's text looked up by a key made anew per frame
    @Benchmark
    public TabListFrame<FormattedCharSequence> b03_typicalFrame(Typical frame, Blackhole blackhole) {
        frame.canvas.blackhole = blackhole;
        return frame(frame);
    }

    // B-04: blinking or scroll state recomputed from scratch per player, a new "–" string per missing cell, an object per player for dropping the hearts of players who left, an object per heart,
    // the columns left out recomputed per row, the shown rows copied instead of viewed while scrolled, a formatter created per frame, which makes every cell's text again, or a header made again in
    // every frame because its fallback is compared wrongly
    @Benchmark
    public TabListFrame<FormattedCharSequence> b04_worstFrame(Worst frame, Blackhole blackhole) {
        frame.canvas.blackhole = blackhole;
        return frame(frame);
    }

    // B-41: making the cells' texts getting slower (a formatter created per cell, a text made twice, a unit translated and joined more than once per text), which B-03 does
    // not show, as its texts are kept between frames
    @Benchmark
    public TabListFrame<FormattedCharSequence> b41_frameWithNewTexts(ModFormats frame, Blackhole blackhole) {
        frame.canvas.blackhole = blackhole;
        frame.state.forgetTexts();
        return frame(frame);
    }

    /**
     * Default client settings, loaded from a new temporary folder, so a benchmark never reads or writes a real config file. Any warning fails the setup: with no file there is nothing to warn about.
     */
    private static ClientSettings defaultSettings() {
        try {
            Path dir = Files.createTempDirectory("scoreline-benchmark");
            // Deleted in the reverse order of registration: the file first, then its folder
            dir.toFile().deleteOnExit();
            dir.resolve(ClientSettings.FILE_NAME).toFile().deleteOnExit();
            return ClientSettings.load(dir, dir.resolve("defaultconfigs"), warning -> {
                throw new IllegalStateException("unexpected settings warning: " + warning);
            });
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Reads a text's characters, for the checks of the setup.
     *
     * @param text the text, in its visual order
     * @return its characters
     */
    private static String string(FormattedCharSequence text) {
        StringBuilder builder = new StringBuilder();
        text.accept((position, style, codepoint) -> {
            builder.appendCodePoint(codepoint);
            return true;
        });
        return builder.toString();
    }

    /** One frame as {@code TabView} draws it: the reader's input, then the decisions, then the painting. */
    private static TabListFrame<FormattedCharSequence> frame(Frame frame) {
        frame.nowMillis += FRAME_MILLIS;
        long tick = frame.nowMillis / TICK_MILLIS;
        if (frame.objectiveKind == ObjectiveKind.HEARTS) {
            frame.dropHealth(tick);
        }

        // What the reader builds each frame: the measured heading, and a new list of entries, each with its measured name and number
        MeasuredText<FormattedCharSequence> objectiveHeader = frame.texts.literal(frame.objectiveHeading);
        List<PlayerEntry<FormattedCharSequence>> players = new ArrayList<>(frame.rows.size());
        for (int i = 0; i < frame.rows.size(); i++) {
            Row row = frame.rows.get(i);
            String score = frame.scoreTexts[i];
            MeasuredText<FormattedCharSequence> number = score == null ? null : frame.texts.literal(score);
            players.add(new PlayerEntry<>(row.id(), row.tabListOrder(), row.isSpectator(), row.teamName(), row.profileName(), frame.texts.literal(row.profileName()), row.latencyMillis(),
                    frame.health[i], number));
        }
        FrameInput<FormattedCharSequence> input = new FrameInput<>(frame.screenWidth, SCREEN_HEIGHT, frame.measured(SERVER_HEADER), frame.measured(SERVER_FOOTER), true, frame.objectiveKind,
                objectiveHeader, players, frame.texts, METRICS, SPACE_WIDTH, frame.nowMillis, tick);

        TabListFrame<FormattedCharSequence> decided = frame.state.decideFrame(input);
        TabListPainter.paint(decided, new TabListColors(TabListColors.DEFAULT_ROW_BACKGROUND), frame.texts, frame.canvas);
        return decided;
    }

    /**
     * The client's language without the client: Minecraft's and Scoreline's English texts, and the visual order as every language of the client makes it. Minecraft's own language outside the client
     * leaves the order as it is, which costs almost nothing.
     */
    private static final class BenchmarkLanguage extends Language {
        private final Map<String, String> translations = new HashMap<>();

        /** Reads Scoreline's English texts. */
        BenchmarkLanguage() {
            try (InputStream stream = BenchmarkLanguage.class.getResourceAsStream("/assets/scoreline/lang/en_us.json")) {
                loadFromJson(stream, translations::put);
            }
            catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public String getOrDefault(String key, String defaultValue) {
            String translation = translations.get(key);
            return translation != null ? translation : DEFAULT_INSTANCE.getOrDefault(key, defaultValue);
        }

        @Override
        public boolean has(String key) {
            return translations.containsKey(key) || DEFAULT_INSTANCE.has(key);
        }

        @Override
        public boolean isDefaultRightToLeft() {
            return false;
        }

        @Override
        public FormattedCharSequence getVisualOrder(FormattedText text) {
            return FormattedBidiReorder.reorder(text, false);
        }
    }

    /** A canvas that hands every call's arguments to the blackhole, so the JIT cannot drop the painting. One overload per type, so nothing is boxed. */
    private static final class BlackholeCanvas implements TabListCanvas<FormattedCharSequence> {
        /** Null in setup, which paints without a blackhole. */
        @Nullable
        Blackhole blackhole;

        @Override
        public void startLayer() {
            consume(0);
        }

        @Override
        public void fill(int left, int top, int right, int bottom, int color) {
            consume(left);
            consume(top);
            consume(right);
            consume(bottom);
            consume(color);
        }

        @Override
        public void horizontalLine(int left, int right, int y, int color) {
            consume(left);
            consume(right);
            consume(y);
            consume(color);
        }

        @Override
        public void text(FormattedCharSequence text, int x, int y, int color) {
            consume(text);
            consume(x);
            consume(y);
            consume(color);
        }

        @Override
        public void drawSprite(ListSprite sprite, int x, int y, int width, int height) {
            consume(sprite);
            consume(x);
            consume(y);
            consume(width);
            consume(height);
        }

        @Override
        public void drawHead(UUID player, int x, int y) {
            consume(player);
            consume(x);
            consume(y);
        }

        @Override
        public void drawItem(String itemId, int x, int y) {
            consume(itemId);
            consume(x);
            consume(y);
        }

        @Override
        public void enableScissor(int left, int top, int right, int bottom) {
            consume(left);
            consume(top);
            consume(right);
            consume(bottom);
        }

        @Override
        public void disableScissor() {
            consume(0);
        }

        private void consume(Object value) {
            if (blackhole != null) {
                blackhole.consume(value);
            }
        }

        private void consume(int value) {
            if (blackhole != null) {
                blackhole.consume(value);
            }
        }
    }
}
