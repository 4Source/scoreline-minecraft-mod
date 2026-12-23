package io.github.foursource.scoreline.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.foursource.scoreline.CapturedLog;
import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

public class ScorelineServerTest {
    private static final int CAP = ServerSettings.BUDGET_CAPACITY.defaultValue();
    /** The refill of the default interval: 1,000 ms less 1 % headroom. */
    private static final long T = 990;

    private static final UUID A_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B_ID = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C_ID = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    private static final String UNKNOWN = "x:unknown";

    /** A block stat, which the server answered only from v0.5 on. */
    private static final String STONE_MINED = "minecraft.mined:minecraft.stone";

    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";

    /** The name of {@link #notAStat}: the form of a stat ID, though no stat type has it. */
    private static final String NOT_A_STAT = "scoreline.test:not.a_stat";

    private static Stat<?> playTime;
    private static Stat<?> deaths;
    private static Stat<?> stoneMined;

    /** A criterion that is not a {@link Stat}, with a name of the stat form, as a mod could create one; it puts itself into vanilla's criteria cache. */
    private static ObjectiveCriteria notAStat;

    @TempDir
    Path dir;

    /** Every warning the settings and the API stats gave, in order. */
    private final List<String> warnings = new ArrayList<>();

    /** The mods' language files: English names for the API stats the tests define, as a missing one is a warning. */
    private final FakeLanguageFiles languageFiles = new FakeLanguageFiles().with("questmod", "en_us", Map.of("stat.done", "Quests Done")).with("shopmod", "en_us", Map.of("stat.sold", "Times Sold"));

    private FakeGameServer game;
    /** The server's settings, loaded from {@link #dir}; the server listens to them as the loader wires it. */
    private ServerSettings settings;
    private ScorelineServer<FakePlayer> server;
    /** The requester; online, and joined unless a test says otherwise. */
    private FakePlayer a;
    private FakePlayer b;
    /** Never joins. */
    private FakePlayer c;

    /** Fills vanilla's registries, so the server resolves stat IDs to the real {@link Stat} objects; takes several seconds, once per JVM. */
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        playTime = Stats.CUSTOM.get(Stats.PLAY_TIME);
        deaths = Stats.CUSTOM.get(Stats.DEATHS);
        stoneMined = Stats.BLOCK_MINED.get(Blocks.STONE);
        // ObjectiveCriteria's constructor is protected, so the test makes a subclass of its own, as a mod would
        notAStat = new ObjectiveCriteria(NOT_A_STAT) {};
    }

    @BeforeEach
    void setUp() {
        game = new FakeGameServer();
        server = newServer();
        a = player(A_ID, 100, 3);
        b = player(B_ID, 200, 4);
        c = player(C_ID, 300, 5);
        game.online.add(a);
    }

    /** No test may pass on settings the store warned about, for example a file it could not read as written, or on an API stat that was left out. */
    @AfterEach
    void noWarnings() {
        assertEquals(List.of(), warnings);
    }

    /**
     * Loads the settings from {@link #dir} and builds a server on them, listening to their changes as the loader wires it.
     *
     * @param definitions the API stats of the server's mods
     * @return the server, without any player joined
     */
    private ScorelineServer<FakePlayer> newServer(StatDefinition... definitions) {
        settings = ServerSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
        ServerStats<FakePlayer> stats = new ServerStats<>(game, List.of(definitions), (message, error) -> warnings.add(message), () -> 0);
        ScorelineServer<FakePlayer> built = new ScorelineServer<>(game, settings, stats, new TranslatedStats(List.of(definitions), languageFiles, modId -> Optional.of("Mod " + modId), warnings::add));
        settings.addListener(built::onRefreshIntervalChanged, ServerSettings.REFRESH_INTERVAL);
        settings.addListener(built::onBudgetCapacityChanged, ServerSettings.BUDGET_CAPACITY);
        return built;
    }

    /** The settings file in {@link #dir}. */
    private Path settingsFile() {
        return dir.resolve(ServerSettings.FILE_NAME);
    }

    /** The hello a server without API stats sends with the given interval. */
    private static HelloPayload hello(int refreshMillis) {
        return new HelloPayload(Protocol.VERSION, refreshMillis, List.of(), List.of());
    }

    /** A player whose client has both client-bound channels; the channel set can be changed. */
    private static FakePlayer player(UUID uuid, int playTimeValue, int deathsValue) {
        return new FakePlayer(uuid, new HashSet<>(Set.of(HelloPayload.TYPE, StatsResponsePayload.TYPE)), Map.of(playTime, playTimeValue, deaths, deathsValue));
    }

    /** Lets {@code A} join and forgets the hello that sent. */
    private void joinA() {
        server.onJoin(a);
        game.sent.clear();
    }

    private static StatsResponsePayload response(List<String> statIds, PlayerStats... rows) {
        return new StatsResponsePayload(statIds, List.of(rows));
    }

    private static String receivedLine(UUID requester, long nowMillis, List<String> ids) {
        return "DEBUG [scoreline.net.payload] Server received: stats_request requester=" + requester + " now=" + nowMillis + "ms statIDs=" + ids;
    }

    private static String lacksChannelLine(UUID requester, long nowMillis) {
        return "DEBUG [scoreline.net] Server: requester=" + requester + " now=" + nowMillis + "ms stats_request was rejected as the requester lacks the response channel";
    }

    private static String refusedLine(UUID requester, long nowMillis) {
        return "DEBUG [scoreline.net] Server: requester=" + requester + " now=" + nowMillis + "ms stats_request was rejected as the requester is not on the server or has used up their budget";
    }

    private static String noneKnownLine(UUID requester, long nowMillis) {
        return "DEBUG [scoreline.net] Server: requester=" + requester + " now=" + nowMillis + "ms stats_request was rejected as none of the requested stat IDs is supported by the server";
    }

    /**
     * Bug: hello not sent, sent twice, or sent to another player; the join line removed
     */
    @Test
    void t204_joinSendsHelloToThePlayerAndLogsIt() {
        try (CapturedLog log = CapturedLog.start()) {
            server.onJoin(a);

            assertEquals(List.of(new FakeGameServer.Sent(a, hello(ServerSettings.REFRESH_INTERVAL.defaultValue()))), game.sent);
            assertEquals(List.of("DEBUG [scoreline.net] Player " + A_ID + " joined the server"), log.lines());
        }
    }

    /**
     * Bug: the gate registration skipped for a client without the hello channel, a send to a client without the hello channel, or the hello gated on the response channel instead
     */
    @Test
    void t205_joinWithoutHelloChannelSendsNothingButRegisters() {
        b.channels().remove(HelloPayload.TYPE);

        server.onJoin(b);
        assertEquals(List.of(), game.sent);

        assertTrue(server.onStatsRequest(b, List.of(DEATHS), 0).isPresent());
    }

    /**
     * Bug: leave not forwarded to the gate; the leave line removed
     */
    @Test
    void t206_leaveLogsAndRefusesLaterRequests() {
        joinA();

        try (CapturedLog log = CapturedLog.start()) {
            server.onLeave(a);
            Optional<StatsResponsePayload> answer = server.onStatsRequest(a, List.of(DEATHS), 0);

            assertEquals(Optional.empty(), answer);
            assertEquals(List.of("DEBUG [scoreline.net] Player " + A_ID + " left the server", receivedLine(A_ID, 0, List.of(DEATHS)), refusedLine(A_ID, 0)), log.lines());
        }
    }

    /**
     * Bug: the budget spent before the channel check
     */
    @Test
    void t207_requestWithoutResponseChannelSpendsNoBudget() {
        joinA();
        a.channels().remove(StatsResponsePayload.TYPE);

        try (CapturedLog log = CapturedLog.start()) {
            List<String> expectedLines = new ArrayList<>();
            for (int i = 0; i < CAP; i++) {
                assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), 0), "request " + (i + 1) + " answered");
                expectedLines.add(receivedLine(A_ID, 0, List.of(DEATHS)));
                expectedLines.add(lacksChannelLine(A_ID, 0));
            }
            assertEquals(expectedLines, log.lines());
        }

        a.channels().add(StatsResponsePayload.TYPE);
        for (int i = 0; i < CAP; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }
    }

    /**
     * Bug: a request from an unknown player answered
     */
    @Test
    void t208_requestFromPlayerWhoNeverJoinedIsRefused() {
        assertEquals(Optional.empty(), server.onStatsRequest(c, List.of(DEATHS), 0));
    }

    /**
     * Bug: the server's gate built with other limits than the default capacity and the default interval's refill
     */
    @Test
    void t209_budgetUsesProtocolLimits() {
        joinA();

        for (int i = 0; i < CAP; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }
        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), 0));
        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), T - 1));
        assertTrue(server.onStatsRequest(a, List.of(DEATHS), T).isPresent());
    }

    /**
     * Bug: an unknown-only request costs nothing, or is answered with an empty response
     */
    @Test
    void t210_unknownOnlyRequestIsRefusedButCostsBudget() {
        joinA();

        try (CapturedLog log = CapturedLog.start()) {
            assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(UNKNOWN), 0));
            assertEquals(List.of(receivedLine(A_ID, 0, List.of(UNKNOWN)), noneKnownLine(A_ID, 0)), log.lines());
        }

        for (int i = 0; i < CAP - 1; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + (CAP - 1) + " refused");
        }
        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), 0));
    }

    /**
     * Bug: an empty response sent
     */
    @Test
    void t211_emptyRequestIsNotAnswered() {
        joinA();

        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(), 0));
    }

    /**
     * Bug: values in a fixed order instead of the request's
     */
    @Test
    void t212_responseKeepsRequestOrderAndDropsUnknownIds() {
        joinA();

        Optional<StatsResponsePayload> answer = server.onStatsRequest(a, List.of(DEATHS, UNKNOWN, PLAY_TIME), 0);

        assertEquals(Optional.of(response(List.of(DEATHS, PLAY_TIME), new PlayerStats(A_ID, List.of(3L, 100L)))), answer);
    }

    /**
     * Bug: only the requester's row, or one player's values in every row
     */
    @Test
    void t213_oneRowPerOnlinePlayerInServerOrder() {
        joinA();
        game.online.clear();
        game.online.addAll(List.of(b, a, c));

        Optional<StatsResponsePayload> answer = server.onStatsRequest(a, List.of(PLAY_TIME, DEATHS), 0);

        assertEquals(Optional.of(response(List.of(PLAY_TIME, DEATHS), new PlayerStats(B_ID, List.of(200L, 4L)), new PlayerStats(A_ID, List.of(100L, 3L)), new PlayerStats(C_ID, List.of(300L, 5L)))),
                answer);
    }

    /**
     * Bug: a value cut on the way to long, or read as unsigned
     */
    @Test
    void t214_extremeStatValuesKeepTheirSign() {
        FakePlayer extreme = new FakePlayer(A_ID, a.channels(), Map.of(playTime, Integer.MAX_VALUE, deaths, -1));
        game.online.set(0, extreme);
        server.onJoin(extreme);

        Optional<StatsResponsePayload> answer = server.onStatsRequest(extreme, List.of(DEATHS, PLAY_TIME), 0);

        assertEquals(Optional.of(response(List.of(DEATHS, PLAY_TIME), new PlayerStats(A_ID, List.of(-1L, 2147483647L)))), answer);
    }

    /**
     * Bug: the request log removed
     */
    @Test
    void t215_everyRequestIsLoggedFirst() {
        joinA();
        List<String> ids = List.of(PLAY_TIME, DEATHS);

        try (CapturedLog log = CapturedLog.start()) {
            assertTrue(server.onStatsRequest(a, ids, 1234).isPresent());
            assertEquals(List.of(receivedLine(A_ID, 1234, ids)), log.lines());
        }

        try (CapturedLog log = CapturedLog.start()) {
            assertEquals(Optional.empty(), server.onStatsRequest(c, ids, 5678));
            assertEquals(List.of(receivedLine(C_ID, 5678, ids), refusedLine(C_ID, 5678)), log.lines());
        }
    }

    /**
     * Bug: the hello still built from the old constant
     */
    @Test
    void t365_helloCarriesTheFilesInterval() throws IOException {
        Files.writeString(settingsFile(), "{\"refreshIntervalMillis\": 700}");
        server = newServer();

        server.onJoin(a);

        assertEquals(List.of(new FakeGameServer.Sent(a, hello(700))), game.sent);
    }

    /**
     * Bug: the hello sent to vanilla clients, or only to the last one who joined
     */
    @Test
    void t366_changeSendsHelloToEveryModdedPlayer() {
        FakePlayer vanilla = new FakePlayer(C_ID, new HashSet<>(), Map.of());
        game.online.clear();
        game.online.addAll(List.of(a, vanilla, b));
        for (FakePlayer player : game.online) {
            server.onJoin(player);
        }
        game.sent.clear();

        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);

        assertEquals(List.of(new FakeGameServer.Sent(a, hello(5000)), new FakeGameServer.Sent(b, hello(5000))), game.sent);
    }

    /**
     * Bug: an unchanged value written and announced on every screen save
     */
    @Test
    void t367_unchangedIntervalSendsAndWritesNothing() throws IOException {
        joinA();
        // An old time, so a rewrite shows even within the file system's time resolution
        FileTime old = FileTime.fromMillis(0);
        Files.setLastModifiedTime(settingsFile(), old);

        settings.set(ServerSettings.REFRESH_INTERVAL, 1000);

        assertEquals(List.of(), game.sent);
        assertEquals(old, Files.getLastModifiedTime(settingsFile()));
    }

    /**
     * Bug: the online list cached at join instead of asked at the change
     */
    @Test
    void t370_playerWhoLeftGetsNoHello() {
        server.onJoin(a);
        server.onLeave(a);
        game.online.remove(a);
        game.sent.clear();

        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);

        assertEquals(List.of(), game.sent);
    }

    /**
     * Bug: the refill left at the interval, so the load run sits on the edge
     */
    @Test
    void t396_defaultRefillHasHeadroom() {
        joinA();
        for (int i = 0; i < CAP; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }

        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), 989));
        assertTrue(server.onStatsRequest(a, List.of(DEATHS), 990).isPresent());
    }

    /**
     * Bug: the gate's refill fixed at construction, or changed only for players who join later
     */
    @Test
    void t402_changeSetsRefillOfJoinedAndLaterPlayers() {
        joinA();
        for (int i = 0; i < CAP; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }

        settings.set(ServerSettings.REFRESH_INTERVAL, 10000);

        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), 9899));
        assertTrue(server.onStatsRequest(a, List.of(DEATHS), 9900).isPresent());

        // A player who joins after the change
        game.online.add(b);
        server.onJoin(b);
        for (int i = 0; i < CAP; i++) {
            assertTrue(server.onStatsRequest(b, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }
        assertFalse(server.onStatsRequest(b, List.of(DEATHS), 9899).isPresent());
        assertTrue(server.onStatsRequest(b, List.of(DEATHS), 9900).isPresent());
    }

    /**
     * Bug: the burst setting ignored by the gate, applied only to players who join later, not wired to the listener, or sending a hello although the interval stayed
     */
    @Test
    void t421_capacityChangeReachesJoinedAndLaterPlayers() {
        joinA();

        settings.set(ServerSettings.BUDGET_CAPACITY, 2);

        // The hello carries only the interval, which stayed
        assertEquals(List.of(), game.sent);
        assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent());
        assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent());
        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), 0));

        game.online.add(b);
        server.onJoin(b);
        assertTrue(server.onStatsRequest(b, List.of(DEATHS), 0).isPresent());
        assertTrue(server.onStatsRequest(b, List.of(DEATHS), 0).isPresent());
        assertEquals(Optional.empty(), server.onStatsRequest(b, List.of(DEATHS), 0));
    }

    /**
     * Bug: the interval read once when the server was built, so a player who joins after a change gets the old hello
     */
    @Test
    void t426_joinAfterChangeGetsNewInterval() {
        joinA();
        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);
        game.sent.clear();

        game.online.add(b);
        server.onJoin(b);

        assertEquals(List.of(new FakeGameServer.Sent(b, hello(5000))), game.sent);
    }

    /**
     * Bug: the hello sent before the gate changed, so a client that follows a shorter interval at once is refused
     */
    @Test
    void t427_gateChangesBeforeHello() {
        joinA();
        for (int i = 0; i < CAP; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }
        // The client asks the moment the hello arrives, 49 ms in: due at the new refill (50 ms less 1 ms), refused at the old one (990 ms)
        List<Boolean> answered = new ArrayList<>();
        game.onSend = sending -> {
            if (sending.payload() instanceof HelloPayload) {
                answered.add(server.onStatsRequest(a, List.of(DEATHS), 49).isPresent());
            }
        };

        settings.set(ServerSettings.REFRESH_INTERVAL, 50);

        assertEquals(List.of(true), answered);
    }

    /**
     * Bug: the server still answering only play time and deaths, so a chosen column stays "–"
     */
    @Test
    void t558_answersABlockStat() {
        FakePlayer miner = new FakePlayer(A_ID, new HashSet<>(Set.of(HelloPayload.TYPE, StatsResponsePayload.TYPE)), Map.of(stoneMined, 64, deaths, 3));
        game.online.clear();
        game.online.add(miner);
        server.onJoin(miner);

        Optional<StatsResponsePayload> answer = server.onStatsRequest(miner, List.of(STONE_MINED, DEATHS), 0);

        assertEquals(Optional.of(response(List.of(STONE_MINED, DEATHS), new PlayerStats(A_ID, List.of(64L, 3L)))), answer);
    }

    /**
     * Bug: an ID that Identifier rejects reaching byName, whose exception drops the requester's connection; an alias answered under a second ID; a criterion that is not a Stat cast and throwing; an
     * unknown ID or a scoreboard criterion answered
     */
    @Test
    void t559_answersOnlyKnownStatsByTheirOwnName() {
        joinA();
        // Checked here, so the case cannot pass because the criterion was never created
        assertEquals(Optional.of(notAStat), ObjectiveCriteria.byName(NOT_A_STAT));
        List<String> requested = List.of("minecraft.custom:Minecraft.jump", // upper case: Identifier throws
                "minecraft.custom:minecraft.no_such_stat", // valid form, no such stat
                "custom:minecraft.jump", // an alias byName resolves to the jump stat
                NOT_A_STAT, // a criterion that is not a stat
                "dummy", // a scoreboard criterion
                DEATHS);

        Optional<StatsResponsePayload> answer = server.onStatsRequest(a, requested, 0);

        assertEquals(Optional.of(response(List.of(DEATHS), new PlayerStats(A_ID, List.of(3L)))), answer);
    }

    /**
     * Bug: rows and IDs out of step, because a stat fills another stat's column
     */
    @Test
    void t681_minecraftAndApiStatsInTheRequestsOrder() {
        StatDefinition done = StatDefinition.general(Identifier.parse("questmod:done"), "stat.done", StatKind.COUNTER, player -> 0).build();
        StatDefinition sold = StatDefinition.about(StatAbout.everyItem(), Identifier.parse("shopmod:sold"), "stat.sold", StatKind.COUNTER, (player, item) -> 0).build();
        game.setApiValue(a, done, () -> 11);
        game.setApiValue(b, done, () -> 12);
        game.setApiValue(a, sold, () -> 21);
        game.setApiValue(b, sold, () -> 22);
        game.online.add(b);
        server = newServer(done, sold);
        joinA();

        String bowsSold = "shopmod.sold:minecraft.bow";
        Optional<StatsResponsePayload> answer = server.onStatsRequest(a, List.of(bowsSold, UNKNOWN, DEATHS, "questmod:done"), 0);

        assertEquals(Optional.of(response(List.of(bowsSold, DEATHS, "questmod:done"), new PlayerStats(A_ID, List.of(21L, 3L, 11L)), new PlayerStats(B_ID, List.of(22L, 4L, 12L)))), answer);
        assertEquals(List.of(Items.BOW, Items.BOW), game.apiReads.stream().filter(read -> read.definition() == sold).map(FakeGameServer.ApiRead::object).toList());
    }

    /**
     * Bug: a mod that kicks a player, or logs one in, while it is asked for a value: a row without the value, or a value in another player's row, because the game's own list is read meanwhile
     */
    @Test
    void t681_playersChangeWhileAModAnswers() {
        StatDefinition done = StatDefinition.general(Identifier.parse("questmod:done"), "stat.done", StatKind.COUNTER, player -> 0).build();
        game.online.add(b);
        server = newServer(done);
        joinA();
        Optional<StatsResponsePayload> both = Optional.of(response(List.of("questmod:done", DEATHS), new PlayerStats(A_ID, List.of(11L, 3L)), new PlayerStats(B_ID, List.of(12L, 4L))));
        List<FakePlayer> online = List.copyOf(game.online);

        game.setApiValue(a, done, () -> {
            game.online.remove(b);
            return 11;
        });
        game.setApiValue(b, done, () -> 12);
        assertEquals(both, server.onStatsRequest(a, List.of("questmod:done", DEATHS), 0), "one leaves");

        game.online.clear();
        game.online.addAll(online);
        game.setApiValue(a, done, () -> {
            game.online.addFirst(b);
            return 11;
        });
        assertEquals(both, server.onStatsRequest(a, List.of("questmod:done", DEATHS), 0), "one joins");
    }

    /**
     * Replaces the server by one with the stat {@code questmod:done}, named "Quests Done" in English and "Erledigte Quests" in German.
     */
    private void newTranslatedServer() {
        languageFiles.with("questmod", "de_de", Map.of("stat.done", "Erledigte Quests"));
        server = newServer(StatDefinition.general(Identifier.parse("questmod:done"), "stat.done", StatKind.COUNTER, player -> 0).build());
    }

    /**
     * Makes the hello the server of {@link #newTranslatedServer} sends.
     *
     * @param refreshMillis the refresh interval
     * @param name the stat's name in the player's language
     * @return the hello
     */
    private static HelloPayload translatedHello(int refreshMillis, String name) {
        StatDescription description = new StatDescription(Identifier.parse("questmod:done"), StatKind.COUNTER, new StatText("stat.done", name), null, ValueFormat.of(Form.NUMBER), null, null);
        return new HelloPayload(3, refreshMillis, List.of(new ModName("questmod", "Mod questmod")), List.of(description));
    }

    /**
     * Sets the language a player's client reports, as the game stores it, and tells the server about it.
     *
     * @param player the player
     * @param language the language
     * @param nowMillis the time of the change
     */
    private void changeLanguage(FakePlayer player, String language, long nowMillis) {
        game.languages.put(player.uuid(), language);
        server.onClientOptionsChanged(player, nowMillis);
    }

    /**
     * Bug: the definitions missing from the hello at the join, or their names in the server's language
     */
    @Test
    void t695_joinSendsTheStatsInThePlayersLanguage() {
        newTranslatedServer();
        game.languages.put(A_ID, "de_de");

        server.onJoin(a);

        assertEquals(List.of(new FakeGameServer.Sent(a, translatedHello(1000, "Erledigte Quests"))), game.sent);
    }

    /**
     * Bug: one player's language sent to all; the definitions lost when the interval changes
     */
    @Test
    void t695_changeOfTheIntervalKeepsEachPlayersLanguage() {
        newTranslatedServer();
        game.languages.put(A_ID, "de_de");
        game.online.add(b);
        server.onJoin(a);
        server.onJoin(b);
        game.sent.clear();

        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);

        assertEquals(List.of(new FakeGameServer.Sent(a, translatedHello(5000, "Erledigte Quests")), new FakeGameServer.Sent(b, translatedHello(5000, "Quests Done"))), game.sent);
    }

    /**
     * Bug: the names staying in the old language until the player joins again, or the first language remembered, so the way back sends nothing
     */
    @Test
    void t696_anotherLanguageSendsOneHello() {
        newTranslatedServer();
        joinA();

        changeLanguage(a, "de_de", 0);
        assertEquals(List.of(new FakeGameServer.Sent(a, translatedHello(1000, "Erledigte Quests"))), game.sent);

        changeLanguage(a, "en_us", 0);
        assertEquals(2, game.sent.size());
        assertEquals(new FakeGameServer.Sent(a, translatedHello(1000, "Quests Done")), game.sent.getLast());
    }

    /**
     * Bug: a hello, or a request of the budget, for every other option the player changes
     */
    @Test
    void t696_sameLanguageSendsNothingAndIsFree() {
        newTranslatedServer();
        joinA();

        for (int i = 0; i < CAP + 1; i++) {
            changeLanguage(a, "en_us", 0);
        }

        assertEquals(List.of(), game.sent);
        for (int i = 0; i < CAP; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }
    }

    /**
     * Bug: a hello of up to half a megabyte that holds what the client already has, for a language the mods are not translated into; the new language not remembered, so every later option pays again
     */
    @ParameterizedTest
    @ValueSource(strings = { "xx_xx", "fr_fr" })
    void t696_languageWithTheSameTextsSendsNothing(String language) {
        newTranslatedServer();
        // French has a file, but no text for the stat
        languageFiles.with("questmod", "fr_fr", Map.of("item.questmod.scroll", "Parchemin"));
        joinA();

        for (int i = 0; i < CAP + 1; i++) {
            changeLanguage(a, language, 0);
        }

        assertEquals(List.of(), game.sent);
        for (int i = 0; i < CAP - 1; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + (CAP - 1) + " refused: only the change itself costs one");
        }

        changeLanguage(a, "de_de", T);
        assertEquals(List.of(new FakeGameServer.Sent(a, translatedHello(1000, "Erledigte Quests"))), game.sent);
    }

    /**
     * Bug: a client that names another made-up language in every packet, and has the server search every pack for each
     */
    @Test
    void t696_madeUpLanguagesAreLookedForWithinTheBudget() {
        newTranslatedServer();
        joinA();

        for (int i = 0; i < CAP + 5; i++) {
            changeLanguage(a, "xx_" + i, 0);
        }

        // Every search counts, also a second one for the same language
        assertEquals(CAP, languageFiles.reads.stream().filter(file -> file.startsWith("questmod/xx_")).count(), languageFiles.reads::toString);
    }

    /**
     * Bug: every pack searched twice for one change, once to compare the texts and once to send them
     */
    @Test
    void t696_newLanguageIsLookedForOnce() {
        newTranslatedServer();
        joinA();
        changeLanguage(a, "de_de", 0);
        game.sent.clear();

        changeLanguage(a, "xx_xx", 0);

        assertEquals(List.of(new FakeGameServer.Sent(a, translatedHello(1000, "Quests Done"))), game.sent);
        assertEquals(1, languageFiles.reads.stream().filter("questmod/xx_xx"::equals).count(), languageFiles.reads::toString);
    }

    /**
     * Bug: the language remembered only at the join, so the hello sent for a new interval goes out again for the language it already had
     */
    @Test
    void t696_helloForTheIntervalCountsAsTheLastOne() {
        newTranslatedServer();
        joinA();
        // The game has stored the new options, but the event has not come yet
        game.languages.put(A_ID, "de_de");
        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);
        game.sent.clear();

        server.onClientOptionsChanged(a, 0);

        assertEquals(List.of(), game.sent);
    }

    /**
     * Bug: a hello sent again although nothing in it depends on the language
     */
    @Test
    void t696_withoutDefinitionsNothingIsSent() {
        joinA();

        changeLanguage(a, "de_de", 0);

        assertEquals(List.of(), game.sent);
    }

    /**
     * Bug: a hello to a player who is not there, or to a client that cannot receive it, which NeoForge refuses to send
     */
    @Test
    void t696_onlyAPlayerWithAHelloGetsAnotherOne() {
        newTranslatedServer();

        changeLanguage(a, "de_de", 0);
        assertEquals(List.of(), game.sent, "before the join");

        joinA();
        a.channels().remove(HelloPayload.TYPE);
        changeLanguage(a, "en_us", 0);
        assertEquals(List.of(), game.sent, "without the channel");
        a.channels().add(HelloPayload.TYPE);

        server.onLeave(a);
        changeLanguage(a, "en_us", 0);
        assertEquals(List.of(), game.sent, "after the leave");

        b.channels().remove(HelloPayload.TYPE);
        server.onJoin(b);
        b.channels().add(HelloPayload.TYPE);
        changeLanguage(b, "de_de", 0);
        assertEquals(List.of(), game.sent, "joined without a hello");
    }

    /**
     * Bug: a client that makes the server send half a megabyte per tick; a change that was refused forgotten for good
     */
    @Test
    void t696_helloCostsARequestOfTheBudget() {
        newTranslatedServer();
        joinA();

        changeLanguage(a, "de_de", 0);
        for (int i = 0; i < CAP - 1; i++) {
            assertTrue(server.onStatsRequest(a, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + (CAP - 1) + " refused");
        }
        assertEquals(Optional.empty(), server.onStatsRequest(a, List.of(DEATHS), 0), "the hello took one");
        game.sent.clear();

        changeLanguage(a, "en_us", 0);
        assertEquals(List.of(), game.sent, "the budget is used up");

        // The client still has the German hello, so the next event after the refill sends the English one
        server.onClientOptionsChanged(a, T);
        assertEquals(List.of(new FakeGameServer.Sent(a, translatedHello(1000, "Quests Done"))), game.sent);
    }
}
