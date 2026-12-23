package io.github.foursource.scoreline.client;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.server.ServerSettings;

/**
 * The client's side of the protocol: the tick with the list shown, hidden and sending on every call, one connection, and a typical and the largest response. Every client requests six chosen columns,
 * the most a player can choose. The network log lines are DEBUG, below the benchmark's log level, so they are not written.
 * <p>
 * Each tick scenario has its own client and connection, so one scenario's sends never count towards another's setup check.
 */
@State(Scope.Thread)
public class ScorelineClientBenchmark {
    /** Milliseconds per client tick (20 ticks per second). */
    private static final long TICK_MILLIS = 50;

    /** Milliseconds between two requests while the list stays shown. */
    private static final int REFRESH_MILLIS = ServerSettings.REFRESH_INTERVAL.defaultValue();

    /** Calls each tick scenario's setup runs before it checks how often its client sent: the ticks of one refresh interval, so the shown list asks exactly once. */
    private static final int SETUP_CALLS = (int) (REFRESH_MILLIS / TICK_MILLIS);

    /** Players in each of the largest responses: the spec's largest server. */
    private static final int LARGEST_RESPONSE_PLAYERS = 50;

    /** A response for a number of players. Only {@link #b30_statsResponse} takes it, so the other benchmarks run once, not once per player count. */
    @State(Scope.Thread)
    public static class Response {
        @Param({ "1", "10", "50" })
        public int players;

        ScorelineClient client;
        StatsResponsePayload response;

        @Setup
        public void setUp() {
            client = new ScorelineClient(new BenchmarkServerConnection(), BenchmarkClientSettings.sixColumns());
            // Without a hello the client drops every response, and the benchmark would measure nothing
            client.onHello(new HelloPayload(Protocol.VERSION, REFRESH_MILLIS, List.of(), List.of()));
            List<PlayerStats> rows = new ArrayList<>(players);
            for (int i = 0; i < players; i++) {
                rows.add(new PlayerStats(new UUID(0, i), List.of(72_000L + i, (long) i)));
            }
            response = new StatsResponsePayload(List.of("minecraft.custom:minecraft.play_time", "minecraft.custom:minecraft.deaths"), rows);

            client.onStatsResponse(response);
            if (client.getStats().value(new UUID(0, 0), "minecraft.custom:minecraft.deaths").isEmpty()) {
                throw new IllegalStateException("the response should be kept, not dropped");
            }
        }
    }

    /**
     * Two responses with every stat ID a response can carry, for 50 players each: the first for UUIDs 0 to 49, the second for 50 to 99. Each call hands over the other one, so every call replaces all
     * 50 rows with other players.
     */
    @State(Scope.Thread)
    public static class LargestResponse {
        ScorelineClient client;
        StatsResponsePayload first;
        StatsResponsePayload second;
        boolean isFirstNext;

        @Setup
        public void setUp() {
            client = new ScorelineClient(new BenchmarkServerConnection(), BenchmarkClientSettings.sixColumns());
            client.onHello(new HelloPayload(Protocol.VERSION, REFRESH_MILLIS, List.of(), List.of()));

            // Playtime and deaths, and 14 IDs of 256 CJK characters the client does not show
            List<String> statIds = new ArrayList<>(Protocol.MAX_STAT_IDS);
            statIds.add("minecraft.custom:minecraft.play_time");
            statIds.add("minecraft.custom:minecraft.deaths");
            for (int i = 0; i < Protocol.MAX_STAT_IDS - 2; i++) {
                statIds.add(String.valueOf((char) (0x4E00 + i)).repeat(Protocol.MAX_STAT_ID_LENGTH));
            }
            first = largestResponse(statIds, 0);
            second = largestResponse(statIds, LARGEST_RESPONSE_PLAYERS);

            client.onStatsResponse(first);
            client.onStatsResponse(second);
            if (client.getStats().value(new UUID(0, LARGEST_RESPONSE_PLAYERS), "minecraft.custom:minecraft.deaths").isEmpty()
                    || client.getStats().value(new UUID(0, 0), "minecraft.custom:minecraft.deaths").isPresent()) {
                throw new IllegalStateException("the second response should replace every row of the first");
            }
            isFirstNext = true;
        }

        /**
         * A response for 50 players from UUID {@code firstPlayer} on, with values as in the protocol benchmark's largest response. The table stores the payload's own {@code Long} objects, as it does
         * for a decoded response.
         */
        private static StatsResponsePayload largestResponse(List<String> statIds, int firstPlayer) {
            List<PlayerStats> rows = new ArrayList<>(LARGEST_RESPONSE_PLAYERS);
            long value = Long.MIN_VALUE;
            for (int i = 0; i < LARGEST_RESPONSE_PLAYERS; i++) {
                List<Long> values = new ArrayList<>(statIds.size());
                for (int s = 0; s < statIds.size(); s++) {
                    values.add(value++);
                }
                rows.add(new PlayerStats(new UUID(0, firstPlayer + i), values));
            }
            return new StatsResponsePayload(statIds, rows);
        }
    }

    private ScorelineClient shownClient;
    private long shownNow;
    private ScorelineClient hiddenClient;
    private long hiddenNow;
    private ScorelineClient sendingClient;
    private long sendingNow;
    private ScorelineClient connectionClient;
    private HelloPayload hello;

    @Setup
    public void setUp() {
        hello = new HelloPayload(Protocol.VERSION, REFRESH_MILLIS, List.of(), List.of());

        BenchmarkServerConnection shownConnection = new BenchmarkServerConnection();
        shownClient = new ScorelineClient(shownConnection, BenchmarkClientSettings.sixColumns());
        shownClient.onHello(hello);
        for (int i = 0; i < SETUP_CALLS; i++) {
            b26_tickShown();
        }
        checkSent(shownConnection, 1, "the shown list should ask once in " + SETUP_CALLS + " ticks");

        BenchmarkServerConnection hiddenConnection = new BenchmarkServerConnection();
        hiddenClient = new ScorelineClient(hiddenConnection, BenchmarkClientSettings.sixColumns());
        hiddenClient.onHello(hello);
        for (int i = 0; i < SETUP_CALLS; i++) {
            b27_tickHidden();
        }
        // With a hello and the channel, the hidden check is what stops the request, not an earlier branch
        if (!hiddenClient.hasServerHello()) {
            throw new IllegalStateException("the hidden list's client should know the server has Scoreline");
        }
        checkSent(hiddenConnection, 0, "the hidden list should never ask");

        BenchmarkServerConnection sendingConnection = new BenchmarkServerConnection();
        sendingClient = new ScorelineClient(sendingConnection, BenchmarkClientSettings.sixColumns());
        sendingClient.onHello(hello);
        for (int i = 0; i < SETUP_CALLS; i++) {
            b28_tickSending();
        }
        checkSent(sendingConnection, SETUP_CALLS, "the shown list should ask on every tick a refresh interval apart");

        connectionClient = new ScorelineClient(new BenchmarkServerConnection(), BenchmarkClientSettings.sixColumns());
    }

    /** Throws unless the connection was given exactly {@code expected} payloads, so a code change cannot quietly turn one scenario into another. */
    private static void checkSent(BenchmarkServerConnection connection, int expected, String scenario) {
        if (connection.sentCount != expected) {
            throw new IllegalStateException(scenario + ": expected " + expected + " requests, sent " + connection.sentCount);
        }
    }

    // B-26: an allocation per tick when no request is due, for example the request IDs rebuilt from the columns on every tick
    @Benchmark
    public boolean b26_tickShown() {
        // The frame first, so the list counts as shown on this call's tick, as in the game. Its result is returned, so the JIT cannot drop the check the view uses
        boolean isOpening = shownClient.onTabViewDrawn();
        shownNow += TICK_MILLIS;
        shownClient.onTick(shownNow);
        return isOpening;
    }

    // B-27: work done before the shown check, paid on almost every tick of the game
    @Benchmark
    public void b27_tickHidden() {
        hiddenNow += TICK_MILLIS;
        hiddenClient.onTick(hiddenNow);
    }

    // B-28: the request built more expensively than the payload's own copy and duplicate check, for example IDs collected from the columns with a stream per request
    @Benchmark
    public boolean b28_tickSending() {
        boolean isOpening = sendingClient.onTabViewDrawn();
        sendingNow += REFRESH_MILLIS;
        sendingClient.onTick(sendingNow);
        return isOpening;
    }

    // B-29: state rebuilt per hello beyond the timer's fields
    @Benchmark
    public ScorelineClient b29_helloDisconnect(Blackhole blackhole) {
        connectionClient.onHello(hello);
        // Hands the client out between the calls, so the JIT cannot drop onHello's writes as overwritten by onDisconnect
        blackhole.consume(connectionClient);
        connectionClient.onDisconnect();
        return connectionClient;
    }

    // B-30: the table rebuilt with more than one entry per player, or cost growing faster than the players
    @Benchmark
    public void b30_statsResponse(Response input) {
        input.client.onStatsResponse(input.response);
    }

    // B-31: values matched by statIds.indexOf per value, the table merged into instead of replaced, or each player's row copied again
    @Benchmark
    public void b31_largestStatsResponse(LargestResponse input) {
        input.client.onStatsResponse(input.isFirstNext ? input.first : input.second);
        input.isFirstNext = !input.isFirstNext;
    }
}
