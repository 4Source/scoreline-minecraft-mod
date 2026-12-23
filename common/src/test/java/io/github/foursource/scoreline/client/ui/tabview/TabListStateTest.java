package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.client.FakeServerConnection;
import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.client.CountFormat;
import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.client.ui.text.StatFormatters;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import io.github.foursource.scoreline.server.ServerSettings;

public class TabListStateTest {
    /** The server's default refresh interval, in milliseconds. */
    private static final int REFRESH_MILLIS = ServerSettings.REFRESH_INTERVAL.defaultValue();

    /** The hello a server with default settings sends. */
    private static final HelloPayload HELLO = new HelloPayload(Protocol.VERSION, REFRESH_MILLIS, List.of(), List.of());

    private static final PlayerEntry<String> A = player(1, "a");
    private static final PlayerEntry<String> B = player(2, "b");
    private static final PlayerEntry<String> C = player(3, "c");

    /** Written out rather than read from the class, so a wrong constant shows up here. */
    private static final String MISSING = "–";
    /** The stat columns' translation keys, which the fake returns as the headers' texts. */
    private static final String PLAY_TIME_KEY = "stat.minecraft.play_time";
    private static final String DEATHS_KEY = "stat.minecraft.deaths";
    private static final String JUMPS_KEY = "stat.minecraft.jump";

    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";
    private static final String JUMPS = "minecraft.custom:minecraft.jump";
    private static final String DIAMOND_ORE_MINED = "minecraft.mined:minecraft.diamond_ore";
    /** A stat of a block no mod registered, which the catalog does not know. */
    private static final String UNKNOWN = "minecraft.mined:somemod.ore";

    /** A stat of a server's mod, which the fake catalog knows only once a test puts it into {@link #serverColumns}. */
    private static final String BALANCE = "examplemod:balance";

    /** The columns the fake catalog knows, as {@code StatCatalog} would give them; {@link #UNKNOWN} is not among them. */
    private static final Map<String, StatColumn> KNOWN_COLUMNS = Map.of(PLAY_TIME, generalColumn(PLAY_TIME, PLAY_TIME_KEY, Form.TIME), DEATHS, generalColumn(DEATHS, DEATHS_KEY, Form.NUMBER), JUMPS,
            generalColumn(JUMPS, JUMPS_KEY, Form.NUMBER), DIAMOND_ORE_MINED, new StatColumn(DIAMOND_ORE_MINED, new StatText("block.minecraft.diamond_ore", null),
                    new StatText("stat_type.minecraft.mined", null), "minecraft:diamond_ore", ValueFormat.of(Form.NUMBER), "minecraft", "minecraft"));

    @TempDir
    Path dir;

    private ScorelineClient client;
    private ClientSettings settings;
    private TabListState state;
    /** How often the fake catalog was asked for each ID, over every state of the test. */
    private final Map<String, Integer> lookUps = new HashMap<>();
    /** The columns of the server the player is on, which the fake catalog knows besides {@link #KNOWN_COLUMNS}; a test changes them as a hello would. */
    private final Map<String, StatColumn> serverColumns = new HashMap<>();

    /** A client without a hello yet, default settings (play time and deaths), and a state with vanilla's order. */
    @BeforeEach
    void setUp() {
        settings = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warning -> {
            throw new AssertionError("unexpected settings warning: " + warning);
        });
        client = new ScorelineClient(new FakeServerConnection(), settings);
        state = newState();
    }

    /** A fresh state on the shared client and settings, with the fake catalog and vanilla's order. */
    private TabListState newState() {
        return new TabListState(client, settings, this::lookUp, new StatFormatters(settings, StatText::key), TabListOrder.VANILLA);
    }

    /**
     * The fake catalog: counts the lookup and gives the column of a known ID.
     *
     * @param statId the stat's ID
     * @return the column from {@link #KNOWN_COLUMNS} or {@link #serverColumns}, or empty for any other ID
     */
    private Optional<StatColumn> lookUp(String statId) {
        lookUps.merge(statId, 1, Integer::sum);
        StatColumn known = KNOWN_COLUMNS.get(statId);
        return Optional.ofNullable(known != null ? known : serverColumns.get(statId));
    }

    /**
     * Makes the column of one of Minecraft's general stats.
     *
     * @param statId the stat's ID
     * @param nameKey the translation key of its name, which the fake returns as the header's text
     * @param form how its values are written
     * @return the column, without type and icon
     */
    private static StatColumn generalColumn(String statId, String nameKey, Form form) {
        return new StatColumn(statId, new StatText(nameKey, null), null, null, ValueFormat.of(form), "minecraft", "minecraft");
    }

    /** The column of {@link #BALANCE}, as a server with its mod describes it. */
    private static StatColumn balanceColumn() {
        return new StatColumn(BALANCE, new StatText("stat.examplemod.balance", "Balance"), null, null, ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
    }

    /** The texts of a frame's stat headers. */
    private static List<String> headerTexts(TabListFrame<String> frame) {
        return frame.headers().stream().map(MeasuredText::text).toList();
    }

    /** One frame's input with the defaults of the test table; a test changes the fields it needs before {@link #build()}. */
    private static final class Input {
        int screenWidth = 427;
        int screenHeight = 240;
        List<MeasuredText<String>> serverHeader = List.of();
        List<MeasuredText<String>> serverFooter = List.of();
        ObjectiveKind objectiveKind = ObjectiveKind.NONE;
        @Nullable
        MeasuredText<String> objectiveHeader = null;
        List<PlayerEntry<String>> players = List.of(entry(A), entry(B), entry(C));
        FakeTexts texts = new FakeTexts();
        long nowMillis = 0;
        long tick = 0;

        FrameInput<String> build() {
            return new FrameInput<>(screenWidth, screenHeight, serverHeader, serverFooter, true, objectiveKind, objectiveHeader, players, texts, new LayoutMetrics(8, 8, 4), 4, nowMillis, tick);
        }
    }

    /**
     * A player with tab-list order 0, no team, not a spectator, with its profile name as display name, 1 px per character, latency 0, health 0 and no number.
     *
     * @param id the low bits of the player's UUID
     * @param name the profile name
     * @return the player's entry
     */
    private static PlayerEntry<String> player(long id, String name) {
        return new PlayerEntry<>(new UUID(0, id), 0, false, "", name, new MeasuredText<>(name, name.length()), 0, 0, null);
    }

    /**
     * The same player in spectator mode, its other fields unchanged.
     *
     * @param player the player
     * @return the player's entry as a spectator
     */
    private static PlayerEntry<String> spectator(PlayerEntry<String> player) {
        return new PlayerEntry<>(player.id(), player.tabListOrder(), true, player.teamName(), player.profileName(), player.name(), player.latencyMillis(), player.health(), player.number());
    }

    /**
     * The player's entry with its profile name as display name, 1 px per character, latency 0, health 0 and no number.
     *
     * @param player the player
     * @return the entry
     */
    private static PlayerEntry<String> entry(PlayerEntry<String> player) {
        return entry(player, player.profileName().length(), 0, null);
    }

    /**
     * The player with its profile name as display name, latency 0 and the given width, health and number.
     *
     * @param player the player
     * @param nameWidth the display name's width in pixels
     * @param health the score of a health objective
     * @param number the score of a number objective, or {@code null} without one
     * @return the entry
     */
    private static PlayerEntry<String> entry(PlayerEntry<String> player, int nameWidth, int health, @Nullable MeasuredText<String> number) {
        return new PlayerEntry<>(player.id(), player.tabListOrder(), player.isSpectator(), player.teamName(), player.profileName(), new MeasuredText<>(player.profileName(), nameWidth), 0, health,
                number);
    }

    /**
     * The player's entry with its profile name as display name, 1 px per character, the given latency, health 0 and no number.
     *
     * @param player the player
     * @param latencyMillis the ping in milliseconds
     * @return the entry
     */
    private static PlayerEntry<String> withLatency(PlayerEntry<String> player, int latencyMillis) {
        return new PlayerEntry<>(player.id(), player.tabListOrder(), player.isSpectator(), player.teamName(), player.profileName(),
                new MeasuredText<>(player.profileName(), player.profileName().length()), latencyMillis, 0, null);
    }

    /**
     * The player's entry with its profile name as display name, 1 px per character, latency 0, the given health and no number.
     *
     * @param player the player
     * @param health the score of a health objective
     * @return the entry
     */
    private static PlayerEntry<String> withHealth(PlayerEntry<String> player, int health) {
        return entry(player, player.profileName().length(), health, null);
    }

    /** {@code count} players "p00", "p01", … with UUIDs 1, 2, …, each name {@code nameWidth} px wide. */
    private static List<PlayerEntry<String>> manyPlayers(int count, int nameWidth) {
        List<PlayerEntry<String>> players = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            players.add(entry(player(i + 1, String.format("p%02d", i)), nameWidth, 0, null));
        }
        return players;
    }

    private static List<String> profileNames(List<FrameRow<String>> rows) {
        return rows.stream().map(row -> row.name().text()).toList();
    }

    /** The one frame of a fresh state for the given player alone, with the given objective. */
    private TabListFrame<String> onlyFrame(ObjectiveKind kind, PlayerEntry<String> entry) {
        Input input = new Input();
        input.objectiveKind = kind;
        input.players = List.of(entry);
        return newState().decideFrame(input.build());
    }

    /** The one row of {@link #onlyFrame}. */
    private FrameRow<String> onlyRow(ObjectiveKind kind, PlayerEntry<String> entry) {
        return onlyFrame(kind, entry).rows().getFirst();
    }

    /** A frame with A alone at the given health and tick, on the shared state. */
    private FrameRow<String> heartsFrame(int health, long tick) {
        Input input = new Input();
        input.objectiveKind = ObjectiveKind.HEARTS;
        input.players = List.of(withHealth(A, health));
        input.tick = tick;
        return state.decideFrame(input.build()).rows().getFirst();
    }

    /** The row's hearts; fails when the row has another objective. */
    @SuppressWarnings("unchecked")
    private static ObjectiveCell.Hearts<String> hearts(FrameRow<String> row) {
        return assertInstanceOf(ObjectiveCell.Hearts.class, row.objective());
    }

    /**
     * Bug: a row built from another player, the ping of another player or a fixed one, stat columns before a hello, or an input value not passed on
     */
    @Test
    void t306_noHelloPassesInputThrough() {
        Input input = new Input();
        PlayerEntry<String> a = withLatency(A, 200);
        input.players = List.of(a);
        // A line each, so a frame that drops them for empty lists is noticed
        input.serverHeader = List.of(new MeasuredText<>("header", 6));
        input.serverFooter = List.of(new MeasuredText<>("footer", 6));

        TabListFrame<String> frame = state.decideFrame(input.build());

        assertEquals(1, frame.rows().size());
        FrameRow<String> row = frame.rows().getFirst();
        assertAll(() -> assertEquals(A.id(), row.player(), "player"), () -> assertSame(a.name(), row.name(), "name"), () -> assertFalse(row.isSpectator(), "isSpectator"),
                () -> assertSame(ObjectiveCell.empty(), row.objective(), "objective"), () -> assertEquals(0, row.objective().width(), "objective width"),
                () -> assertEquals(List.of(), row.stats(), "stats"), () -> assertEquals(ListSprite.PING_4, row.ping(), "ping"), () -> assertEquals(List.of(), frame.headers(), "headers"),
                () -> assertEquals(-1, frame.layout().headerRowTop(), "headerRowTop"), () -> assertEquals(427, frame.screenWidth(), "screenWidth"),
                () -> assertSame(input.serverHeader, frame.serverHeader(), "serverHeader"), () -> assertSame(input.serverFooter, frame.serverFooter(), "serverFooter"));
    }

    /**
     * Bug: input order drawn, or the caller's list sorted in place
     */
    @Test
    void t307_rowsSortedInputUntouched() {
        Input input = new Input();
        // Mutable, so a sort in place does not throw but changes the caller's order
        input.players = new ArrayList<>(List.of(entry(C), entry(A), entry(B)));

        TabListFrame<String> frame = state.decideFrame(input.build());

        assertEquals(List.of("a", "b", "c"), profileNames(frame.rows()));
        assertEquals(List.of("c", "a", "b"), input.players.stream().map(PlayerEntry::profileName).toList());
    }

    /**
     * Bug: stat columns ("–" only) on a server without Scoreline or after an invalid hello, or no columns after a valid one
     */
    @Test
    void t304_statColumnsOnlyAfterValidHello() {
        TabListFrame<String> noHello = state.decideFrame(new Input().build());

        client.onHello(new HelloPayload(0, REFRESH_MILLIS, List.of(), List.of()));
        TabListFrame<String> invalidHello = state.decideFrame(new Input().build());

        client.onHello(HELLO);
        TabListFrame<String> validHello = state.decideFrame(new Input().build());

        assertAll(() -> assertEquals(List.of(), headerTexts(noHello), "no hello: headers"), () -> assertEquals(List.of(), noHello.rows().getFirst().stats(), "no hello: stats"),
                () -> assertEquals(List.of(), headerTexts(invalidHello), "invalid hello: headers"), () -> assertEquals(List.of(), invalidHello.rows().getFirst().stats(), "invalid hello: stats"),
                () -> assertEquals(List.of(PLAY_TIME_KEY, DEATHS_KEY), headerTexts(validHello), "valid hello: headers"),
                () -> assertEquals(2, validHello.rows().getFirst().stats().size(), "valid hello: stats"));
    }

    /**
     * Bug: the previous server's columns shown on the next server, which may not have Scoreline
     */
    @Test
    void t305_disconnectRemovesStatColumns() {
        client.onHello(HELLO);

        client.onDisconnect();
        TabListFrame<String> frame = state.decideFrame(new Input().build());

        assertAll(() -> assertEquals(List.of(), headerTexts(frame), "headers"), () -> assertEquals(List.of(), frame.rows().getFirst().stats(), "stats"));
    }

    /**
     * Bug: missing values shown as 0, a new "–" per missing cell, values in the wrong column, a header made from another key, or headers not measured or out of order
     */
    @Test
    void t308_statsAndHeaders() {
        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL);
        client.onHello(HELLO);
        client.onStatsResponse(new StatsResponsePayload(List.of(PLAY_TIME, DEATHS), List.of(new PlayerStats(A.id(), List.of(72_000L, 3L)))));
        Input input = new Input();
        input.players = List.of(entry(A), entry(B));
        input.texts.withWidth(PLAY_TIME_KEY, 70);

        TabListFrame<String> frame = state.decideFrame(input.build());

        FrameRow<String> a = frame.rows().get(0);
        FrameRow<String> b = frame.rows().get(1);
        String playTime = TimeFormat.DECIMAL.format(72_000);
        String deaths = CountFormat.GROUPED.format(3);
        assertAll(() -> assertEquals(List.of(new MeasuredText<>(playTime, playTime.length()), new MeasuredText<>(deaths, deaths.length())), a.stats(), "A's stats"),
                () -> assertEquals(List.of(new MeasuredText<>(MISSING, 1), new MeasuredText<>(MISSING, 1)), b.stats(), "B's stats"),
                () -> assertSame(b.stats().get(0), b.stats().get(1), "one text for every missing cell"), () -> assertEquals(70, frame.layout().statWidths().get(0), "play time column"),
                () -> assertEquals(List.of(new MeasuredText<>(PLAY_TIME_KEY, 70), new MeasuredText<>(DEATHS_KEY, DEATHS_KEY.length())), frame.headers(), "headers"));
    }

    /**
     * Bug: gap or space left out, a blank number format given a column, a missing score drawn, spectators given an objective, or a spectator not marked as one
     */
    @Test
    void t309_objectivePerKind() {
        MeasuredText<String> number = new MeasuredText<>("n", 20);
        FrameRow<String> none = onlyRow(ObjectiveKind.NONE, entry(A));
        TabListFrame<String> integer = onlyFrame(ObjectiveKind.INTEGER, entry(A, 1, 0, number));
        FrameRow<String> noNumber = onlyRow(ObjectiveKind.INTEGER, entry(A));
        // A blank number format: vanilla gives it no column
        FrameRow<String> blankNumber = onlyRow(ObjectiveKind.INTEGER, entry(A, 1, 0, new MeasuredText<>("", 0)));
        TabListFrame<String> hearts = onlyFrame(ObjectiveKind.HEARTS, entry(A, 1, 20, null));
        FrameRow<String> spectatorHearts = onlyRow(ObjectiveKind.HEARTS, entry(spectator(A), 1, 20, null));
        FrameRow<String> spectatorInteger = onlyRow(ObjectiveKind.INTEGER, entry(spectator(A), 1, 0, number));

        assertAll(() -> assertSame(ObjectiveCell.empty(), none.objective(), "NONE"), () -> assertEquals(new ObjectiveCell.Score<>(number, 1 + 4), integer.rows().getFirst().objective(), "INTEGER"),
                () -> assertEquals(1 + 4 + 20, integer.layout().objectiveWidth(), "INTEGER width"), () -> assertSame(ObjectiveCell.empty(), noNumber.objective(), "INTEGER without a number"),
                () -> assertSame(ObjectiveCell.empty(), blankNumber.objective(), "INTEGER with a blank number"),
                () -> assertEquals(new ObjectiveCell.Hearts<>(20, 20, false), hearts.rows().getFirst().objective(), "HEARTS"),
                () -> assertEquals(1 + 90, hearts.layout().objectiveWidth(), "HEARTS width"), () -> assertSame(ObjectiveCell.empty(), spectatorHearts.objective(), "spectator HEARTS"),
                () -> assertTrue(spectatorHearts.isSpectator(), "spectator HEARTS isSpectator"), () -> assertSame(ObjectiveCell.empty(), spectatorInteger.objective(), "spectator INTEGER"),
                () -> assertTrue(spectatorInteger.isSpectator(), "spectator INTEGER isSpectator"));
    }

    /**
     * Bug: a new HealthBlink every frame, so a drop never blinks, or the tick not passed
     */
    @Test
    void t310_heartsBlinkAcrossFrames() {
        HealthBlink expected = new HealthBlink(20);

        ObjectiveCell.Hearts<String> first = hearts(heartsFrame(20, 0));
        assertAll(() -> assertFalse(first.isBlinking(), "blinking at 0"), () -> assertEquals(20, first.displayedHealth(), "displayed at 0"));

        expected.update(18, 3);
        ObjectiveCell.Hearts<String> atThree = hearts(heartsFrame(18, 3));
        expected.update(18, 6);
        boolean expectedBlinkingAtSix = expected.isBlinking(6);
        int expectedDisplayedAtSix = expected.displayedValue();
        ObjectiveCell.Hearts<String> atSix = hearts(heartsFrame(18, 6));

        // Written out next to HealthBlink's answer, so a changed HealthBlink cannot hide a missed blink
        assertAll(() -> assertEquals(18, atThree.health(), "health at 3"), () -> assertFalse(atThree.isBlinking(), "blinking at 3"),
                () -> assertEquals(20, atThree.displayedHealth(), "displayed at 3"), () -> assertTrue(atSix.isBlinking(), "blinking at 6"),
                () -> assertEquals(20, atSix.displayedHealth(), "displayed at 6"), () -> assertEquals(expectedBlinkingAtSix, atSix.isBlinking(), "HealthBlink's blinking at 6"),
                () -> assertEquals(expectedDisplayedAtSix, atSix.displayedHealth(), "HealthBlink's displayed at 6"));
    }

    /**
     * Bug: hearts kept from the last showing, so a change made while the list was closed blinks
     */
    @Test
    void t311_reopenedListStartsHeartsAfresh() {
        heartsFrame(20, 0);
        client.onTick(50);
        // A tick without a frame: the list counts as closed (onTabViewDrawn, T-277)
        client.onTick(100);

        ObjectiveCell.Hearts<String> cell = hearts(heartsFrame(18, 2));

        assertAll(() -> assertFalse(cell.isBlinking(), "isBlinking"), () -> assertEquals(18, cell.displayedHealth(), "displayedHealth"));
    }

    /**
     * Bug: the HealthBlink of a player who left or became a spectator kept, so the return shows the old health
     */
    @Test
    void t312_absentPlayerLosesHearts() {
        assertAll(() -> assertEquals(18, displayedAfterReturn(List.of(withHealth(A, 20))), "B left"),
                () -> assertEquals(18, displayedAfterReturn(List.of(withHealth(A, 20), entry(spectator(B), 1, 20, null))), "B a spectator"));
    }

    /** B's displayed health when A and B are at 20, then the middle frame's players are shown, then B returns at 18; on a fresh state. */
    private int displayedAfterReturn(List<PlayerEntry<String>> middleFrame) {
        TabListState fresh = newState();
        Input input = new Input();
        input.objectiveKind = ObjectiveKind.HEARTS;

        input.players = List.of(withHealth(A, 20), withHealth(B, 20));
        fresh.decideFrame(input.build());
        input.players = middleFrame;
        input.tick = 1;
        fresh.decideFrame(input.build());
        input.players = List.of(withHealth(A, 20), withHealth(B, 18));
        input.tick = 2;

        return hearts(fresh.decideFrame(input.build()).rows().get(1)).displayedHealth();
    }

    /**
     * Bug: only shown rows counted, headers or numbers left out of the scroll, a negative overflow, or the frame's time not passed
     */
    @Test
    void t313_scrollFromLargestOverflow() {
        // The last of 25 in sorted order is 300 px wide but below the last row
        Input wide = new Input();
        wide.screenWidth = 320;
        wide.players = manyPlayers(25, 10);
        PlayerEntry<String> last = wide.players.getLast();
        wide.players.set(24, entry(last, 300, 0, null));
        wide.nowMillis = 12_345;
        TabListFrame<String> wideFrame = state.decideFrame(wide.build());
        assertAll(() -> assertFalse(profileNames(wideFrame.shownRows()).contains("p24"), "p24 not shown"),
                () -> assertEquals(300 - wideFrame.layout().nameWidth(), wideFrame.scroll().maxOverflow(), "hidden wide name"),
                () -> assertEquals(12_345, wideFrame.scroll().nowMillis(), "nowMillis"));

        Input narrow = new Input();
        narrow.screenWidth = 320;
        narrow.players = manyPlayers(25, 10);
        assertEquals(0, state.decideFrame(narrow.build()).scroll().maxOverflow(), "names 10 px");

        client.onHello(HELLO);

        Input header = new Input();
        header.screenWidth = 320;
        header.players = List.of(entry(A, 10, 0, null), entry(B, 10, 0, null), entry(C, 10, 0, null));
        header.texts.withWidth(PLAY_TIME_KEY, 300);
        TabListFrame<String> headerFrame = state.decideFrame(header.build());
        assertEquals(300 - headerFrame.layout().statWidths().get(0), headerFrame.scroll().maxOverflow(), "wide header");

        // Headers narrower than their columns, and no rows: every overflow is negative
        Input empty = new Input();
        empty.players = List.of();
        empty.texts.withWidth(PLAY_TIME_KEY, 3).withWidth(DEATHS_KEY, 3);
        assertEquals(0, state.decideFrame(empty.build()).scroll().maxOverflow(), "never below 0");
    }

    /**
     * Bug: numbers left out of the scroll
     */
    @Test
    void t313_scrollCountsNumbers() {
        Input input = new Input();
        input.screenWidth = 320;
        input.objectiveKind = ObjectiveKind.INTEGER;
        input.players = List.of(entry(A, 1, 0, new MeasuredText<>("n", 300)), entry(B), entry(C));

        TabListFrame<String> frame = state.decideFrame(input.build());

        assertEquals(1 + 4 + 300 - frame.layout().objectiveWidth(), frame.scroll().maxOverflow());
    }

    /**
     * Bug: the header of a left-out column read past the layout's columns
     */
    @Test
    void t314_leftOutColumnHeaderNotRead() {
        client.onHello(HELLO);
        client.onStatsResponse(new StatsResponsePayload(List.of(DEATHS), List.of(new PlayerStats(A.id(), List.of(7L)))));
        Input input = new Input();
        input.screenWidth = 320;
        input.players = List.of(entry(A, 300, 0, null), entry(B, 300, 0, null), entry(C, 300, 0, null));
        input.texts.withWidth("7", 260);

        TabListFrame<String> frame = assertDoesNotThrow(() -> state.decideFrame(input.build()));

        assertAll(() -> assertEquals(List.of(8), frame.layout().statWidths(), "deaths left out"), () -> assertTrue(frame.rows().stream().allMatch(row -> row.stats().size() == 2), "two stats per row"),
                () -> assertEquals(2, frame.headers().size(), "headers"), () -> assertEquals(300 - frame.layout().nameWidth(), frame.scroll().maxOverflow(), "maxOverflow"),
                () -> assertEquals(68, frame.scroll().maxOverflow(), "maxOverflow written out"));
    }

    /**
     * Bug: the server's header or footer passed as a line count or left out, so the list overlaps the header or runs into the footer
     */
    @Test
    void t334_serverHeaderAndFooterHeights() {
        Input input = new Input();
        input.screenHeight = 100;
        input.players = manyPlayers(25, 3);
        input.serverHeader = List.of(new MeasuredText<>("first", 5), new MeasuredText<>("second", 6));
        input.serverFooter = List.of(new MeasuredText<>("footer", 6));

        TabListFrame<String> frame = state.decideFrame(input.build());

        assertAll(() -> assertEquals(10 + 2 * 9 + 1, frame.layout().top(), "top below the header"), () -> assertEquals((100 - 29 - (9 + 1)) / 9, frame.layout().rowCount(), "rows above the footer"));
    }

    /**
     * Bug: a row lost to "+N more", an off-by-one in the shown rows, or a crash on an empty list
     */
    @Test
    void t315_shownRowsAndEmptyList() {
        Input many = new Input();
        many.players = manyPlayers(21, 3);
        TabListFrame<String> frame = state.decideFrame(many.build());
        assertAll(() -> assertEquals(21, frame.rows().size(), "rows"), () -> assertEquals(frame.rows().subList(0, 20), frame.shownRows(), "shownRows"));

        Input none = new Input();
        none.players = List.of();
        TabListFrame<String> empty = assertDoesNotThrow(() -> state.decideFrame(none.build()));
        assertAll(() -> assertEquals(List.of(), empty.rows(), "rows"), () -> assertEquals(List.of(), empty.shownRows(), "shownRows"));
    }

    /** The one frame of a fresh state for A alone with a 10 px number and the given objective heading, as in T-342. */
    private TabListFrame<String> numberWithHeading(@Nullable MeasuredText<String> objectiveHeader) {
        Input input = new Input();
        input.objectiveKind = ObjectiveKind.INTEGER;
        input.objectiveHeader = objectiveHeader;
        input.players = List.of(entry(A, 1, 0, new MeasuredText<>("n", 10)));
        return newState().decideFrame(input.build());
    }

    /**
     * Bug: the gap left out of the heading's width, or the heading not passed to the painter
     */
    @Test
    void t342_objectiveHeadingWidthAndFrame() {
        MeasuredText<String> heading = new MeasuredText<>("Kills", 30);
        TabListFrame<String> withHeading = numberWithHeading(heading);
        TabListFrame<String> withoutHeading = numberWithHeading(null);

        assertAll(() -> assertEquals(1 + 30, withHeading.layout().objectiveWidth(), "heading: objectiveWidth"), () -> assertSame(heading, withHeading.objectiveHeader(), "heading: frame"),
                () -> assertEquals(1 + 4 + 10, withoutHeading.layout().objectiveWidth(), "no heading: objectiveWidth"), () -> assertNull(withoutHeading.objectiveHeader(), "no heading: frame"),
                () -> assertEquals(-1, withoutHeading.layout().headerRowTop(), "no heading: headerRowTop"));
    }

    /**
     * Bug: a heading that is not shown lengthening the scroll, or a shown one not scrolling
     */
    @Test
    void t343_objectiveHeadingScrollsOnlyWhenShown() {
        Input hearts = new Input();
        hearts.screenWidth = 320;
        hearts.objectiveKind = ObjectiveKind.HEARTS;
        hearts.objectiveHeader = new MeasuredText<>("h", 200);
        hearts.players = List.of(entry(A, 200, 20, null), entry(B, 200, 20, null), entry(C, 200, 20, null));
        TabListFrame<String> shown = state.decideFrame(hearts.build());

        // Every player a spectator: no objective, so no heading, though the input has one
        Input spectators = new Input();
        spectators.screenWidth = 320;
        spectators.objectiveKind = ObjectiveKind.HEARTS;
        spectators.objectiveHeader = new MeasuredText<>("h", 200);
        spectators.players = List.of(entry(spectator(A), 10, 20, null), entry(spectator(B), 10, 20, null), entry(spectator(C), 10, 20, null));
        TabListFrame<String> hidden = state.decideFrame(spectators.build());

        // The headings give way to the hearts' 91, names shrink to 270 - (9 + 91 + 13) = 157; the heading's overflow is larger than the names' 43
        assertAll(() -> assertEquals(91, shown.layout().objectiveWidth(), "objectiveWidth"), () -> assertEquals(270 - (9 + 91 + 13), shown.layout().nameWidth(), "nameWidth"),
                () -> assertEquals(1 + 200 - 91, shown.scroll().maxOverflow(), "shown heading: maxOverflow"), () -> assertEquals(0, hidden.scroll().maxOverflow(), "spectators: maxOverflow"));
    }

    /**
     * Bug: the time format setting ignored, read once instead of per frame, or applied to count columns
     */
    @Test
    void t377_timeFormatFromSettings() {
        client.onHello(HELLO);
        client.onStatsResponse(new StatsResponsePayload(List.of(PLAY_TIME, DEATHS), List.of(new PlayerStats(A.id(), List.of(108_000L, 12L)))));
        Input input = new Input();
        input.players = List.of(entry(A));

        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL);
        List<String> decimal = state.decideFrame(input.build()).rows().getFirst().stats().stream().map(MeasuredText::text).toList();
        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.LABELED);
        List<String> labeled = state.decideFrame(input.build()).rows().getFirst().stats().stream().map(MeasuredText::text).toList();

        assertAll(() -> assertEquals(List.of("1.50 h", "12"), decimal, "DECIMAL"), () -> assertEquals(List.of("01 h 30 m 00 s", "12"), labeled, "LABELED"));
    }

    /**
     * Bug: a left-out column shifting the values of the next one
     */
    @Test
    void t498_unknownColumnLeftOut() {
        settings.set(ClientSettings.STAT_COLUMNS, List.of(JUMPS, UNKNOWN, DEATHS, "", "", ""));
        client.onHello(HELLO);
        // The server knows the stat the client does not, so its value must not land in the next column
        client.onStatsResponse(new StatsResponsePayload(List.of(JUMPS, UNKNOWN, DEATHS), List.of(new PlayerStats(A.id(), List.of(42L, 99L, 3L)))));
        Input input = new Input();
        input.players = List.of(entry(A));

        TabListFrame<String> frame = state.decideFrame(input.build());

        assertAll(() -> assertEquals(List.of(JUMPS_KEY, DEATHS_KEY), headerTexts(frame), "headers"),
                () -> assertEquals(List.of("42", "3"), frame.rows().getFirst().stats().stream().map(MeasuredText::text).toList(), "values"),
                () -> assertEquals(List.of("", ""), frame.headerIcons(), "headerIcons"));
    }

    /**
     * Bug: an icon without room; a style change not shown until the columns change
     */
    @Test
    void t499_iconWidthFollowsTheStyle() {
        settings.set(ClientSettings.HEADER_STYLE, ColumnHeaderStyle.ICON_NAME_AND_TYPE);
        settings.set(ClientSettings.STAT_COLUMNS, List.of(DIAMOND_ORE_MINED, "", "", "", "", ""));
        client.onHello(HELLO);
        String headerText = "block.minecraft.diamond_ore: stat_type.minecraft.mined";
        Input input = new Input();
        input.texts.withFormat(StatColumn.NAME_AND_TYPE_KEY, "%s: %s").withWidth(headerText, 50);

        TabListFrame<String> withIcon = state.decideFrame(input.build());
        settings.set(ClientSettings.HEADER_STYLE, ColumnHeaderStyle.NAME_AND_TYPE);
        TabListFrame<String> withoutIcon = state.decideFrame(input.build());

        // The icon's 9 px written out, so a wrong HEADER_ICON_WIDTH shows up here
        assertAll(() -> assertEquals(List.of(headerText), headerTexts(withIcon), "with icon: headers"),
                () -> assertEquals(List.of("minecraft:diamond_ore"), withIcon.headerIcons(), "with icon: headerIcons"),
                () -> assertEquals(List.of(50 + 9), withIcon.layout().statWidths(), "with icon: column width"),
                () -> assertEquals(List.of(headerText), headerTexts(withoutIcon), "without icon: headers"), () -> assertEquals(List.of(""), withoutIcon.headerIcons(), "without icon: headerIcons"),
                () -> assertEquals(List.of(50), withoutIcon.layout().statWidths(), "without icon: column width"));
    }

    /**
     * Bug: columns looked up every frame, or a change not shown
     */
    @Test
    void t500_columnsLookedUpOnlyWhenTheyChange() {
        client.onHello(HELLO);

        state.decideFrame(new Input().build());
        state.decideFrame(new Input().build());
        Map<String, Integer> afterTwoFrames = Map.copyOf(lookUps);

        settings.set(ClientSettings.STAT_COLUMNS, List.of(PLAY_TIME, DEATHS, JUMPS, "", "", ""));
        TabListFrame<String> changed = state.decideFrame(new Input().build());
        Map<String, Integer> afterChange = Map.copyOf(lookUps);
        state.decideFrame(new Input().build());

        assertAll(() -> assertEquals(Map.of(PLAY_TIME, 1, DEATHS, 1), afterTwoFrames, "two frames, the default columns"),
                () -> assertEquals(List.of(PLAY_TIME_KEY, DEATHS_KEY, JUMPS_KEY), headerTexts(changed), "the frame after the change"),
                () -> assertEquals(1, afterChange.get(JUMPS), "the new ID looked up once"), () -> assertEquals(afterChange, lookUps, "no lookup in the frame after"));
    }

    /**
     * The frame of 50 players "p00" to "p49" on the shared state; the screen has room for 20 of them.
     *
     * @return the decided frame
     */
    private TabListFrame<String> fiftyPlayersFrame() {
        Input input = new Input();
        input.players = manyPlayers(50, 10);
        return state.decideFrame(input.build());
    }

    /** Lets two ticks pass without a frame, after which the list counts as closed. */
    private void closeList() {
        client.onTick(0);
        client.onTick(50);
    }

    /**
     * Bug: the direction reversed, a scroll past an end kept, or the wheel taken while the list is closed
     */
    @Test
    void t508_wheelMovesTheShownList() {
        fiftyPlayersFrame();
        assertTrue(state.onScroll(-3), "shown: wheel down taken");
        assertEquals(3, fiftyPlayersFrame().layout().firstPlayer(), "3 rows down");

        assertTrue(state.onScroll(10), "shown: wheel up taken");
        assertEquals(0, fiftyPlayersFrame().layout().firstPlayer(), "stops at the top");
        assertTrue(state.onScroll(-1), "shown: wheel down at the top taken");
        assertEquals(1, fiftyPlayersFrame().layout().firstPlayer(), "the steps past the top are forgotten");

        closeList();
        assertFalse(state.onScroll(-3), "closed: wheel left to the game");
        // The client hears of the opening frame here, so the state's next frame continues the showing and keeps its position
        client.onTabViewDrawn();
        assertEquals(1, fiftyPlayersFrame().layout().firstPlayer(), "nothing moved while closed");
    }

    /**
     * Bug: the list reopening scrolled, so the top players seem gone
     */
    @Test
    void t509_reopenedListStartsAtTheTop() {
        fiftyPlayersFrame();
        state.onScroll(-5);
        assertEquals(5, fiftyPlayersFrame().layout().firstPlayer(), "scrolled to 5");
        assertEquals(5, fiftyPlayersFrame().layout().firstPlayer(), "kept while the list stays open");

        closeList();

        assertEquals(0, fiftyPlayersFrame().layout().firstPlayer(), "reopened");
    }

    /**
     * Bug: the header row scrolled away with the players, or a player drawn over it
     */
    @Test
    void t511_headersStayWhileScrolling() {
        client.onHello(HELLO);
        Input input = new Input();
        input.players = manyPlayers(50, 10);
        input.serverHeader = List.of(new MeasuredText<>("header", 6));
        TabListFrame<String> top = state.decideFrame(input.build());
        state.onScroll(-30);
        TabListFrame<String> bottom = state.decideFrame(input.build());

        assertAll(() -> assertEquals(0, top.layout().firstPlayer(), "first frame: firstPlayer"), () -> assertEquals(30, bottom.layout().firstPlayer(), "scrolled: firstPlayer"),
                () -> assertEquals(List.of(PLAY_TIME_KEY, DEATHS_KEY), headerTexts(bottom), "header texts"), () -> assertEquals(top.headers(), bottom.headers(), "same headers"),
                () -> assertEquals(input.serverHeader, bottom.serverHeader(), "server's header lines"),
                () -> assertEquals(top.layout().headerTop(), bottom.layout().headerTop(), "y of the server's header"),
                // Below the server's one line: 10 + 9 + 1
                () -> assertEquals(20, top.layout().headerRowTop(), "y of the header row"), () -> assertEquals(20, bottom.layout().headerRowTop(), "scrolled: y of the header row"),
                () -> assertEquals(20 + 9, bottom.layout().rowTop(0), "the first row right below the header row"),
                () -> assertEquals("p30", bottom.shownRows().getFirst().name().text(), "first shown row"), () -> assertEquals("p49", bottom.shownRows().getLast().name().text(), "last shown row"),
                () -> assertEquals(20, bottom.shownRows().size(), "shown rows"));
    }

    /**
     * A response with a play time and deaths for each player, in the order given.
     *
     * @param values each player's play time in ticks and deaths, for {@link #A}, {@link #B} and so on
     */
    private void answer(long[]... values) {
        List<PlayerStats> rows = new ArrayList<>();
        List<PlayerEntry<String>> players = List.of(A, B, C);
        for (int i = 0; i < values.length; i++) {
            rows.add(new PlayerStats(players.get(i).id(), List.of(values[i][0], values[i][1])));
        }
        client.onStatsResponse(new StatsResponsePayload(List.of(PLAY_TIME, DEATHS), rows));
    }

    /** The stat cells of a frame as texts, row by row. */
    private static List<List<String>> cells(TabListFrame<String> frame) {
        return frame.rows().stream().map(row -> row.stats().stream().map(MeasuredText::text).toList()).toList();
    }

    /** The texts made since the last call, without the "–" that every frame makes once. */
    private static List<String> takeCellTexts(Input input) {
        return input.texts.takeLiterals().stream().filter(text -> !text.equals(MISSING)).toList();
    }

    /** An input with the players A and B, whose play times are 1 and 2 minutes and whose deaths are 3 and 4; its first frame is drawn and its texts are taken. */
    private Input shownInput() {
        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.DIGITAL);
        client.onHello(HELLO);
        answer(new long[] { 1_200, 3 }, new long[] { 2_400, 4 });
        Input input = new Input();
        input.players = List.of(entry(A), entry(B));
        assertEquals(List.of(List.of("00:01:00", "3"), List.of("00:02:00", "4")), cells(state.decideFrame(input.build())), "first frame");
        assertEquals(List.of("00:01:00", "3", "00:02:00", "4"), takeCellTexts(input), "texts of the first frame");
        return input;
    }

    /**
     * Bug: every text made again each frame
     */
    @Test
    void t589_unchangedCellsKeepTheirTexts() {
        Input input = shownInput();
        TabListFrame<String> second = state.decideFrame(input.build());
        TabListFrame<String> third = state.decideFrame(input.build());

        assertAll(() -> assertEquals(List.of(), takeCellTexts(input), "texts made"), () -> assertEquals(List.of(List.of("00:01:00", "3"), List.of("00:02:00", "4")), cells(third), "texts shown"),
                () -> assertSame(second.rows().getFirst().stats().getFirst(), third.rows().getFirst().stats().getFirst(), "the same text"));
    }

    /**
     * Bug: an old value kept, or all texts cleared by a response
     */
    @Test
    void t590_onlyAChangedValueMakesItsText() {
        Input input = shownInput();
        answer(new long[] { 1_200, 3 }, new long[] { 2_400, 5 });

        assertEquals(List.of(List.of("00:01:00", "3"), List.of("00:02:00", "5")), cells(state.decideFrame(input.build())), "texts shown");
        assertEquals(List.of("5"), takeCellTexts(input), "texts made");
    }

    /**
     * Bug: a text kept in the old format, or under the wrong column
     */
    @Test
    void t591_formatAndColumnsChangeTheTexts() {
        Input input = shownInput();
        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL);
        assertEquals(List.of(List.of("1.00 min", "3"), List.of("2.00 min", "4")), cells(state.decideFrame(input.build())), "other format");
        assertEquals(List.of("1.00 min", "2.00 min"), takeCellTexts(input), "only the times made again");

        settings.set(ClientSettings.STAT_COLUMNS, List.of(DEATHS, PLAY_TIME, "", "", "", ""));
        assertEquals(List.of(List.of("3", "1.00 min"), List.of("4", "2.00 min")), cells(state.decideFrame(input.build())), "columns swapped");

        settings.set(ClientSettings.STAT_COLUMNS, List.of(DEATHS, "", "", "", "", ""));
        assertEquals(List.of(List.of("3"), List.of("4")), cells(state.decideFrame(input.build())), "a column less");

        settings.set(ClientSettings.STAT_COLUMNS, List.of(DEATHS, JUMPS, PLAY_TIME, "", "", ""));
        assertEquals(List.of(List.of("3", MISSING, "1.00 min"), List.of("4", MISSING, "2.00 min")), cells(state.decideFrame(input.build())), "more columns");
    }

    /**
     * Bug: texts of players who left kept for the whole session
     */
    @Test
    void t592_absentPlayersLoseTheirTexts() {
        Input input = shownInput();
        input.players = List.of(entry(A));
        state.decideFrame(input.build());
        input.players = List.of(entry(A), entry(B));
        state.decideFrame(input.build());
        assertEquals(List.of("00:02:00", "4"), takeCellTexts(input), "B left and came back");

        closeList();
        state.decideFrame(input.build());
        assertEquals(List.of("00:01:00", "3", "00:02:00", "4"), takeCellTexts(input), "reopened");
    }

    /**
     * Bug: columns as wide as in the old font
     */
    @Test
    void t593_anotherFontMeasuresAgain() {
        Input input = shownInput();
        input.texts.withWidth("3", 30);
        assertEquals(1, state.decideFrame(input.build()).rows().getFirst().stats().get(1).width(), "not told yet");
        state.forgetTexts();
        assertEquals(30, state.decideFrame(input.build()).rows().getFirst().stats().get(1).width(), "told of the font");

        input.texts = new FakeTexts().withWidth("3", 40);
        assertEquals(40, state.decideFrame(input.build()).rows().getFirst().stats().get(1).width(), "other texts");
    }

    /**
     * Bug: columns of the old server kept after its stats changed; a lookup per frame from then on; a list that jumps, or makes its cells' texts again, at a {@code /reload}
     */
    @Test
    void t704_forgottenColumnsLookedUpAgainOnce() {
        client.onHello(HELLO);
        answer(new long[] { 1_200, 3 });
        Input input = new Input();
        input.players = manyPlayers(50, 10);
        state.decideFrame(input.build());
        state.onScroll(-5);
        TabListFrame<String> before = state.decideFrame(input.build());
        Map<String, Integer> lookUpsBefore = Map.copyOf(lookUps);

        // A /reload that changes none of the shown columns
        state.forgetColumns();
        TabListFrame<String> after = state.decideFrame(input.build());
        Map<String, Integer> lookUpsAfter = Map.copyOf(lookUps);
        state.decideFrame(input.build());

        assertAll(() -> assertEquals(Map.of(PLAY_TIME, 1, DEATHS, 1), lookUpsBefore, "before"), () -> assertEquals(Map.of(PLAY_TIME, 2, DEATHS, 2), lookUpsAfter, "looked up again"),
                () -> assertEquals(lookUpsAfter, lookUps, "only in the next frame"), () -> assertEquals(5, after.layout().firstPlayer(), "the scroll position stays"),
                // p00 is A, the only player with values
                () -> assertEquals("p00", after.rows().getFirst().name().text(), "the first row is A"),
                () -> assertSame(before.rows().getFirst().stats().getFirst(), after.rows().getFirst().stats().getFirst(), "a cell's text stays"));

        // The next server has a stat the last one lacked
        settings.set(ClientSettings.STAT_COLUMNS, List.of(PLAY_TIME, BALANCE, "", "", "", ""));
        TabListFrame<String> withoutBalance = state.decideFrame(input.build());
        serverColumns.put(BALANCE, balanceColumn());
        TabListFrame<String> notTold = state.decideFrame(input.build());
        state.forgetColumns();
        TabListFrame<String> told = state.decideFrame(input.build());

        assertAll(() -> assertEquals(List.of(PLAY_TIME_KEY), headerTexts(withoutBalance), "the stat unknown"),
                () -> assertEquals(List.of(PLAY_TIME_KEY), headerTexts(notTold), "known, but the state not told"),
                () -> assertEquals(List.of(PLAY_TIME_KEY, "Balance"), headerTexts(told), "after forgetColumns"));
    }

    /**
     * Bug: the list shown to a player alone without columns to fill, or the last server's hello still counting
     */
    @Test
    void t744_statColumnsOnlyWithValidHello() {
        boolean noHello = state.hasStatColumns();
        client.onHello(new HelloPayload(0, REFRESH_MILLIS, List.of(), List.of()));
        boolean invalidHello = state.hasStatColumns();
        client.onHello(HELLO);
        boolean validHello = state.hasStatColumns();
        client.onDisconnect();
        boolean disconnected = state.hasStatColumns();

        assertAll(() -> assertFalse(noHello, "no hello"), () -> assertFalse(invalidHello, "invalid hello"), () -> assertTrue(validHello, "valid hello"),
                () -> assertFalse(disconnected, "after the disconnect"));
    }

    /**
     * Bug: the chosen IDs counted instead of the known columns
     */
    @Test
    void t745_onlyKnownColumnsCount() {
        client.onHello(HELLO);

        settings.set(ClientSettings.STAT_COLUMNS, List.of("", "", "", "", "", ""));
        assertFalse(state.hasStatColumns(), "no columns");
        settings.set(ClientSettings.STAT_COLUMNS, List.of(UNKNOWN, "", "", "", "", ""));
        assertFalse(state.hasStatColumns(), "only an unknown stat");
        settings.set(ClientSettings.STAT_COLUMNS, List.of(UNKNOWN, DEATHS, "", "", "", ""));
        assertTrue(state.hasStatColumns(), "an unknown and a known stat");
    }

    /**
     * Bug: an old answer kept until the next frame, which never comes while the list is hidden
     */
    @Test
    void t746_changedColumnsCountWithoutAFrame() {
        client.onHello(HELLO);
        assertTrue(state.hasStatColumns(), "the default columns");

        settings.set(ClientSettings.STAT_COLUMNS, List.of("", "", "", "", "", ""));
        assertFalse(state.hasStatColumns(), "all columns cleared");
        settings.set(ClientSettings.STAT_COLUMNS, List.of(JUMPS, "", "", "", "", ""));
        assertTrue(state.hasStatColumns(), "a column chosen again");
    }

    /**
     * Bug: asking counts as drawing, so requests are sent and the wheel is taken while the list is hidden
     */
    @Test
    void t747_askingDoesNotShowTheList() {
        client.onHello(HELLO);

        assertTrue(state.hasStatColumns(), "has columns");
        assertFalse(client.isTabViewShown(), "not shown");
    }

    /**
     * Bug: the list stays hidden for a player whose only columns are stats of the server's mods
     */
    @Test
    void t748_serverStatCountsOnceKnown() {
        client.onHello(HELLO);
        settings.set(ClientSettings.STAT_COLUMNS, List.of(BALANCE, "", "", "", "", ""));
        assertFalse(state.hasStatColumns(), "the stat unknown");

        serverColumns.put(BALANCE, balanceColumn());
        state.forgetColumns();
        assertTrue(state.hasStatColumns(), "the server has the stat");
    }
}
