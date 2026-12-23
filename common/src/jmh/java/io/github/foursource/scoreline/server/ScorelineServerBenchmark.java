package io.github.foursource.scoreline.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsRequestPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;

/**
 * The server's answer to a stats request, with one row per online player: a typical request, the largest one a client can send, both also with stats of other mods, and a flood of requests after the
 * budget is used up. Joins and leaves run once per player, not per message, so they are not benchmarked. The network log lines are DEBUG, below the benchmark's log level, so they are not written.
 */
@State(Scope.Thread)
public class ScorelineServerBenchmark {
    /** Players online in the largest request and the flood: the spec's largest server. */
    private static final int MOST_PLAYERS = 50;

    /** A typical request, answered for a number of players. Only {@link #b23_answer} takes it, so the other benchmarks run once, not once per player count. */
    @State(Scope.Thread)
    public static class TypicalRequest {
        @Param({ "1", "10", "50" })
        public int players;

        ScorelineServer<UUID> server;
        UUID requester;
        List<String> requested;
        /** Advances by one refresh interval per call, longer than the refill, so the budget never runs out. */
        long now;

        @Setup
        public void setUp() {
            server = joinedServer(players, List.of());
            requester = new UUID(0, 0);
            requested = List.of("minecraft.custom:minecraft.play_time", "minecraft.custom:minecraft.deaths");
            checkAnswered(server.onStatsRequest(requester, requested, now), 2, players);
        }
    }

    /** The largest request the decoder accepts, answered for {@link #MOST_PLAYERS} players. */
    @State(Scope.Thread)
    public static class LargestRequest {
        ScorelineServer<UUID> server;
        UUID requester;
        List<String> requested;
        /** Advances by one refresh interval per call, longer than the refill, so the budget never runs out. */
        long now;

        @Setup
        public void setUp() {
            server = joinedServer(MOST_PLAYERS, List.of());
            requester = new UUID(0, 0);
            requested = largestRequestIds();
            checkAnswered(server.onStatsRequest(requester, requested, now), Protocol.MAX_STAT_IDS, MOST_PLAYERS);
        }
    }

    /** A typical request of a server with other mods' stats: six columns, half of them API stats, answered for ten players. */
    @State(Scope.Thread)
    public static class ApiRequest {
        private static final int PLAYERS = 10;

        ScorelineServer<UUID> server;
        UUID requester;
        List<String> requested;
        /** Advances by one refresh interval per call, longer than the refill, so the budget never runs out. */
        long now;

        @Setup
        public void setUp() {
            bootstrap();
            server = joinedServer(PLAYERS,
                    List.of(StatDefinition.general(Identifier.parse("questmod:quests_completed"), "stat.quests", StatKind.COUNTER, player -> 0).build(),
                            StatDefinition.general(Identifier.parse("economymod:balance"), "stat.balance", StatKind.GAUGE, player -> 0).build(),
                            StatDefinition.about(StatAbout.item(Items.DIAMOND_PICKAXE), Identifier.parse("shopmod:times_sold"), "stat.sold", StatKind.COUNTER, (player, item) -> 0).build()));
            requester = new UUID(0, 0);
            requested = decoded(List.of("minecraft.custom:minecraft.play_time", "questmod:quests_completed", "minecraft.custom:minecraft.deaths", "economymod:balance",
                    "shopmod.times_sold:minecraft.diamond_pickaxe", "minecraft.mined:minecraft.diamond_ore"));
            checkAllValues(server.onStatsRequest(requester, requested, now), requested.size(), PLAYERS);
        }
    }

    /** The largest request, only of API stats, each of another definition about every item, on a server with the most definitions there may be. */
    @State(Scope.Thread)
    public static class LargestApiRequest {
        ScorelineServer<UUID> server;
        UUID requester;
        List<String> requested;
        /** Advances by one refresh interval per call, longer than the refill, so the budget never runs out. */
        long now;

        @Setup
        public void setUp() {
            bootstrap();
            List<StatDefinition> definitions = new ArrayList<>(Protocol.MAX_DEFINITIONS);
            for (int i = 0; i < Protocol.MAX_DEFINITIONS; i++) {
                definitions.add(StatDefinition.about(StatAbout.everyItem(), Identifier.parse("shopmod:sold_" + i), "stat.sold", StatKind.COUNTER, (player, item) -> 0).build());
            }
            server = joinedServer(MOST_PLAYERS, definitions);
            requester = new UUID(0, 0);
            // The last definitions, which a search from the first one finds latest
            List<String> ids = new ArrayList<>(Protocol.MAX_STAT_IDS);
            for (int i = Protocol.MAX_DEFINITIONS - Protocol.MAX_STAT_IDS; i < Protocol.MAX_DEFINITIONS; i++) {
                ids.add("shopmod.sold_" + i + ":minecraft.diamond_pickaxe");
            }
            requested = decoded(ids);
            checkAllValues(server.onStatsRequest(requester, requested, now), Protocol.MAX_STAT_IDS, MOST_PLAYERS);
        }
    }

    /**
     * The most IDs a request may carry, each of the longest valid form, half of them a Minecraft stat's and half a general API stat's, none naming a stat, from a requester with budget left, so every
     * ID is checked and looked up.
     */
    @State(Scope.Thread)
    public static class UnknownRequest {
        ScorelineServer<UUID> server;
        UUID requester;
        List<String> requested;
        /** Advances by one refresh interval per call, longer than the refill, so the budget never runs out. */
        long now;

        @Setup
        public void setUp() {
            server = joinedServer(MOST_PLAYERS, List.of());
            requester = new UUID(0, 0);
            requested = unknownRequestIds();
            if (server.onStatsRequest(requester, requested, now).isPresent()) {
                throw new IllegalStateException("a request of unknown stats should be answered with nothing");
            }
            // Answered at the next interval, so the empty answer above came from the IDs and not from the budget
            now += ServerSettings.REFRESH_INTERVAL.defaultValue();
            checkAnswered(server.onStatsRequest(requester, List.of("minecraft.custom:minecraft.deaths"), now), 1, MOST_PLAYERS);
        }
    }

    /** The largest request again, from a requester whose budget is used up, so every call is refused. */
    @State(Scope.Thread)
    public static class RequestFlood {
        /**
         * The fixed time of every request. A real clock value is far outside -128 to 127, so the time boxed for the log lines' arguments allocates as in the game; at 0 it would come from Java's Long
         * cache.
         */
        public static final long FLOOD_MILLIS = 1_000_000;

        ScorelineServer<UUID> server;
        UUID requester;
        List<String> requested;
        /** {@link #FLOOD_MILLIS} in a field, so the JIT cannot fold the time into the budget's arithmetic. */
        long now = FLOOD_MILLIS;

        @Setup
        public void setUp() {
            server = joinedServer(MOST_PLAYERS, List.of());
            requester = new UUID(0, 0);
            requested = largestRequestIds();
            // Use up the budget at the flood's time; nothing refills, since the time never moves on. Each of these is answered, so the refusal below comes from the budget and not from an
            // earlier branch
            for (int i = 0; i < ServerSettings.BUDGET_CAPACITY.defaultValue(); i++) {
                checkAnswered(server.onStatsRequest(requester, requested, now), Protocol.MAX_STAT_IDS, MOST_PLAYERS);
            }
            if (server.onStatsRequest(requester, requested, now).isPresent()) {
                throw new IllegalStateException("a request after the budget is used up should be refused");
            }
        }
    }

    /**
     * Default settings, loaded from a new temporary folder, so a benchmark never reads or writes a real config file. Any warning fails the setup: with no file there is nothing to warn about.
     */
    private static ServerSettings defaultSettings() {
        try {
            Path dir = Files.createTempDirectory("scoreline-benchmark");
            // Deleted in the reverse order of registration: the file first, then its folder
            dir.toFile().deleteOnExit();
            dir.resolve(ServerSettings.FILE_NAME).toFile().deleteOnExit();
            return ServerSettings.load(dir, dir.resolve("defaultconfigs"), warning -> {
                throw new IllegalStateException("unexpected settings warning: " + warning);
            });
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Fills vanilla's registries, through which the server resolves stat IDs and a definition finds its item. */
    private static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * Makes a server with default settings and joined players, UUIDs 0 to {@code players - 1}. It reads the real clock, as in the game. A warning fails the setup: every definition must stay.
     *
     * @param players how many players are online
     * @param definitions the API stats of the server's mods
     * @return the server
     */
    private static ScorelineServer<UUID> joinedServer(int players, List<StatDefinition> definitions) {
        bootstrap();

        List<UUID> online = new ArrayList<>(players);
        for (int i = 0; i < players; i++) {
            online.add(new UUID(0, i));
        }
        BenchmarkGameServer game = new BenchmarkGameServer(online);
        List<String> warnings = new ArrayList<>();
        ServerStats<UUID> stats = new ServerStats<>(game, definitions, (message, error) -> warnings.add(message), System::nanoTime);
        // Only now: a pause of a busy machine can make any later answer slow, which is a warning too
        if (!warnings.isEmpty()) {
            throw new IllegalStateException("unexpected warnings about the API stats: " + warnings);
        }
        // Only the hello needs the texts, and no benchmark here measures it: without language files each stat has only its key, with a warning nobody needs
        TranslatedStats translatedStats = new TranslatedStats(definitions, (namespace, language) -> Map.of(), modId -> Optional.empty(), warning -> {
        });
        ScorelineServer<UUID> server = new ScorelineServer<>(game, defaultSettings(), stats, translatedStats);
        for (UUID player : online) {
            server.onJoin(player);
        }
        return server;
    }

    /**
     * The largest request the decoder accepts that the server answers in full: 16 known stats, the blocks mined of 16 blocks. Decoded from its bytes, so the server gets the strings a client's request
     * gives it.
     */
    private static List<String> largestRequestIds() {
        List<String> blocks = List.of("stone", "granite", "diorite", "andesite", "dirt", "grass_block", "cobblestone", "oak_planks", "sand", "gravel", "gold_ore", "iron_ore", "coal_ore", "oak_log",
                "glass", "deepslate");
        List<String> ids = new ArrayList<>(Protocol.MAX_STAT_IDS);
        for (String block : blocks) {
            ids.add("minecraft.mined:minecraft." + block);
        }
        return decoded(ids);
    }

    /**
     * The most IDs a request may carry, each of a valid form and the longest length, none naming a stat: in turn {@code minecraft.custom:minecraft.} and {@code questmod:}, the form of a general API
     * stat, a two-digit number that keeps them apart, then {@code a} up to 256 characters. Decoded from its bytes, so the server gets the strings a client's request gives it.
     */
    private static List<String> unknownRequestIds() {
        List<String> ids = new ArrayList<>(Protocol.MAX_STAT_IDS);
        for (int i = 0; i < Protocol.MAX_STAT_IDS; i++) {
            String start = (i % 2 == 0 ? "minecraft.custom:minecraft." : "questmod:") + String.format("%02d", i);
            ids.add(start + "a".repeat(Protocol.MAX_STAT_ID_LENGTH - start.length()));
        }
        return decoded(ids);
    }

    /**
     * The IDs as a client's request delivers them: encoded and decoded again, so each is a new string, as in the game.
     *
     * @param ids the IDs to send
     * @return the decoded IDs, in the same order
     */
    private static List<String> decoded(List<String> ids) {
        ByteBuf buffer = Unpooled.buffer();
        StatsRequestPayload.STREAM_CODEC.encode(buffer, new StatsRequestPayload(ids));
        return StatsRequestPayload.STREAM_CODEC.decode(buffer).statIds();
    }

    /** Throws unless the answer is there with the given number of stats and rows, so a code change cannot quietly turn the scenario into a refusal. */
    private static void checkAnswered(Optional<StatsResponsePayload> answer, int statCount, int rowCount) {
        if (answer.isEmpty() || answer.get().statIds().size() != statCount || answer.get().players().size() != rowCount) {
            throw new IllegalStateException("the request should be answered with " + statCount + " stats and " + rowCount + " rows, not " + answer);
        }
    }

    /** Throws unless the answer is there in full and no value is missing, so a definition that was switched off cannot quietly make the benchmark fast. */
    private static void checkAllValues(Optional<StatsResponsePayload> answer, int statCount, int rowCount) {
        checkAnswered(answer, statCount, rowCount);
        for (PlayerStats row : answer.orElseThrow().players()) {
            if (row.values().contains(StatDefinition.NO_VALUE)) {
                throw new IllegalStateException("every stat should have a value: " + row);
            }
        }
    }

    // B-23: work per player beyond one row: stat IDs resolved per player, or rows copied
    @Benchmark
    public Optional<StatsResponsePayload> b23_answer(TypicalRequest input) {
        input.now += ServerSettings.REFRESH_INTERVAL.defaultValue();
        return input.server.onStatsRequest(input.requester, input.requested, input.now);
    }

    // B-24: a stat looked up again per player, or a lookup creating objects once its stat exists (an Identifier parsed although the criteria cache holds it)
    @Benchmark
    public Optional<StatsResponsePayload> b24_answerLargestRequest(LargestRequest input) {
        input.now += ServerSettings.REFRESH_INTERVAL.defaultValue();
        return input.server.onStatsRequest(input.requester, input.requested, input.now);
    }

    // B-25: work before the budget check (IDs filtered, stats read), which a flooding client would get for free
    @Benchmark
    public Optional<StatsResponsePayload> b25_refuseFlood(RequestFlood input) {
        return input.server.onStatsRequest(input.requester, input.requested, input.now);
    }

    // B-40: the ID pattern compiled per call, a string cut out of an ID no definition can have, or a miss cached, so a client grows the server's memory with made-up IDs
    @Benchmark
    public Optional<StatsResponsePayload> b40_answerUnknownStats(UnknownRequest input) {
        input.now += ServerSettings.REFRESH_INTERVAL.defaultValue();
        return input.server.onStatsRequest(input.requester, input.requested, input.now);
    }

    // B-42: a clock reading per player instead of one per stat, or an object per value of an API stat
    @Benchmark
    public Optional<StatsResponsePayload> b42_answerApiStats(ApiRequest input) {
        input.now += ServerSettings.REFRESH_INTERVAL.defaultValue();
        return input.server.onStatsRequest(input.requester, input.requested, input.now);
    }

    // B-43: the definitions searched although the stat was found before, or every item listed to test one
    @Benchmark
    public Optional<StatsResponsePayload> b43_answerLargestApiRequest(LargestApiRequest input) {
        input.now += ServerSettings.REFRESH_INTERVAL.defaultValue();
        return input.server.onStatsRequest(input.requester, input.requested, input.now);
    }
}
