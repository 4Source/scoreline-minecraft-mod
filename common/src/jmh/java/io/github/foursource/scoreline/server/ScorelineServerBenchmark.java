package io.github.foursource.scoreline.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.StatsRequestPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * The server's answer to a stats request, with one row per online player: a typical request, the largest one a client can send, and a flood of requests after the budget is used up. Joins and leaves
 * run once per player, not per message, so they are not benchmarked. The network log lines are DEBUG, below the benchmark's log level, so they are not written.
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
            server = joinedServer(players);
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
            server = joinedServer(MOST_PLAYERS);
            requester = new UUID(0, 0);
            requested = largestRequestIds();
            checkAnswered(server.onStatsRequest(requester, requested, now), Protocol.MAX_STAT_IDS, MOST_PLAYERS);
        }
    }

    /** The most IDs a request may carry, each of the longest valid form, none naming a stat, from a requester with budget left, so every ID is checked and looked up. */
    @State(Scope.Thread)
    public static class UnknownRequest {
        ScorelineServer<UUID> server;
        UUID requester;
        List<String> requested;
        /** Advances by one refresh interval per call, longer than the refill, so the budget never runs out. */
        long now;

        @Setup
        public void setUp() {
            server = joinedServer(MOST_PLAYERS);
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
            server = joinedServer(MOST_PLAYERS);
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

    /** A server with default settings and {@code players} joined players, UUIDs 0 to {@code players - 1}. */
    private static ScorelineServer<UUID> joinedServer(int players) {
        // The server resolves stat IDs through vanilla's registries, which the bootstrap fills
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        List<UUID> online = new ArrayList<>(players);
        for (int i = 0; i < players; i++) {
            online.add(new UUID(0, i));
        }
        ScorelineServer<UUID> server = new ScorelineServer<>(new BenchmarkGameServer(online), defaultSettings());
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
     * The most IDs a request may carry, each of the valid form and the longest length, none naming a stat: {@code minecraft.custom:minecraft.}, a two-digit number that keeps them apart, then
     * {@code a} up to 256 characters. Decoded from its bytes, so the server gets the strings a client's request gives it.
     */
    private static List<String> unknownRequestIds() {
        String prefix = "minecraft.custom:minecraft.";
        List<String> ids = new ArrayList<>(Protocol.MAX_STAT_IDS);
        for (int i = 0; i < Protocol.MAX_STAT_IDS; i++) {
            String start = prefix + String.format("%02d", i);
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

    // B-40: the ID pattern compiled per call, or a miss cached, so a client grows the server's memory with made-up IDs
    @Benchmark
    public Optional<StatsResponsePayload> b40_answerUnknownStats(UnknownRequest input) {
        input.now += ServerSettings.REFRESH_INTERVAL.defaultValue();
        return input.server.onStatsRequest(input.requester, input.requested, input.now);
    }
}
