package io.github.foursource.scoreline.client;

import static io.github.foursource.scoreline.net.Protocol.DEATHS;
import static io.github.foursource.scoreline.net.Protocol.PLAY_TIME;
import static io.github.foursource.scoreline.net.Protocol.REFRESH_SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.CapturedLog;
import io.github.foursource.scoreline.client.ui.tabview.StatColumn;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsRequestPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;

public class ScorelineClientTest {
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    /** The one request the client sends in v0.3: playtime and deaths, written out so a change to the columns shows up here. */
    private static final StatsRequestPayload REQUEST = new StatsRequestPayload(List.of(PLAY_TIME, DEATHS));

    private FakeServerConnection connection;
    private ScorelineClient client;

    /** A connection whose server has the request channel, and a client that has not had a hello yet. */
    @BeforeEach
    void setUp() {
        connection = new FakeServerConnection();
        connection.channels.add(StatsRequestPayload.TYPE);
        client = new ScorelineClient(connection);
    }

    /** One frame of the list, then the next client tick: the list is shown during that tick. */
    private void drawAndTick(long nowMillis) {
        client.onTabViewDrawn();
        client.onTick(nowMillis);
    }

    /** A response with playtime and deaths for the given players. */
    private static StatsResponsePayload response(PlayerStats... players) {
        return new StatsResponsePayload(List.of(PLAY_TIME, DEATHS), List.of(players));
    }

    /**
     * Bug: wrong IDs or order, or nothing sent
     */
    @Test
    void t216_shownAfterHelloSendsRequest() {
        client.onHello(HelloPayload.current());

        drawAndTick(0);

        assertEquals(List.of(REQUEST), connection.sent);
    }

    /**
     * Bug: the timer not asked, so a server without the mod is asked; the hello's version not passed on, so an invalid hello enables requests
     */
    @Test
    void t217_noValidHelloSendsNothing() {
        drawAndTick(0);
        assertEquals(List.of(), connection.sent);

        client.onHello(new HelloPayload(0, REFRESH_SECONDS));
        drawAndTick(1);
        assertEquals(List.of(), connection.sent);
    }

    /**
     * Bug: requests sent to a server that cannot take them
     */
    @Test
    void t218_noRequestChannelSendsNothing() {
        connection.channels.clear();
        client.onHello(HelloPayload.current());

        drawAndTick(0);

        assertEquals(List.of(), connection.sent);
    }

    /**
     * Bug: the timer asked before the channel check: it records the showing at 0, so nothing is sent until R
     */
    @Test
    void t219_timerNotAskedWithoutChannel() {
        connection.channels.clear();
        client.onHello(HelloPayload.current());
        drawAndTick(0);

        connection.channels.add(StatsRequestPayload.TYPE);
        drawAndTick(1);

        assertEquals(List.of(REQUEST), connection.sent);
    }

    /**
     * Bug: the time, the shown state or the hello's interval not passed on to the timer
     */
    @Test
    void t220_shownListSendsOncePerHelloInterval() {
        // Not the protocol's default interval, so a client that ignores the hello's value fails
        client.onHello(new HelloPayload(1, 5));

        drawAndTick(0);
        assertEquals(List.of(REQUEST), connection.sent);

        drawAndTick(4_999);
        assertEquals(List.of(REQUEST), connection.sent);

        drawAndTick(5_000);
        assertEquals(List.of(REQUEST, REQUEST), connection.sent);
    }

    /**
     * Bug: the shown state ignored, so the client keeps asking while the list is closed
     */
    @Test
    void t221_notDrawnSendsNothing() {
        client.onHello(HelloPayload.current());

        client.onTick(0);
        assertEquals(List.of(), connection.sent);

        drawAndTick(1);
        // Closed, and a whole interval has passed: a client that ignores the shown state would ask again here
        client.onTick(1 + REFRESH_SECONDS * 1000L);
        assertEquals(List.of(REQUEST), connection.sent);
    }

    /**
     * Bug: onDisconnect not forwarded
     */
    @Test
    void t222_disconnectStopsRequestsUntilNextHello() {
        client.onHello(HelloPayload.current());
        client.onDisconnect();

        drawAndTick(0);
        assertEquals(List.of(), connection.sent);

        client.onHello(HelloPayload.current());
        drawAndTick(1);
        assertEquals(List.of(REQUEST), connection.sent);
    }

    /**
     * Bug: the hello log removed, its values swapped, or written at INFO into players' consoles
     */
    @Test
    void t223_helloIsLogged() {
        try (CapturedLog log = CapturedLog.start()) {
            client.onHello(new HelloPayload(1, 2));

            assertEquals(List.of("DEBUG [scoreline.net.payload] Client received: hello version=1 refresh=2s"), log.lines());
        }
    }

    /**
     * Bug: the response log removed, one line per player kept, the player count wrong, or written at INFO
     */
    @Test
    void t224_responseLogsOneLine() {
        client.onHello(HelloPayload.current());

        try (CapturedLog log = CapturedLog.start()) {
            client.onStatsResponse(response(new PlayerStats(A, List.of(11L, 12L)), new PlayerStats(B, List.of(21L, 22L)), new PlayerStats(C, List.of(31L, 32L))));

            assertEquals(List.of("DEBUG [scoreline.net.payload] Client received: stats_response statIds=[minecraft.custom:minecraft.play_time, minecraft.custom:minecraft.deaths] players=3"),
                    log.lines());
        }
    }

    /**
     * Bug: an empty response ignored, so players who all left keep their values; the loop bound by the wrong list
     */
    @Test
    void t225_responseWithoutPlayersEmptiesTable() {
        client.onHello(HelloPayload.current());
        client.onStatsResponse(response(new PlayerStats(A, List.of(1L, 2L))));

        try (CapturedLog log = CapturedLog.start()) {
            client.onStatsResponse(response());

            assertEquals(List.of("DEBUG [scoreline.net.payload] Client received: stats_response statIds=[minecraft.custom:minecraft.play_time, minecraft.custom:minecraft.deaths] players=0"),
                    log.lines());
        }
        assertEquals(OptionalLong.empty(), client.getStats().value(A, DEATHS));
    }

    /**
     * Bug: the request's IDs not taken from the columns, so request and columns drift apart
     */
    @Test
    void t233_requestAsksForTheColumnsStats() {
        client.onHello(HelloPayload.current());

        drawAndTick(0);

        List<String> columnIds = StatColumn.FIXED.stream().map(StatColumn::statId).toList();
        assertEquals(List.of(new StatsRequestPayload(columnIds)), connection.sent);
    }

    /**
     * Bug: the drawn flag not reset after a tick, so closing the list is never seen and the next showing does not ask at once
     */
    @Test
    void t235_drawnFlagResetEachTick() {
        client.onHello(HelloPayload.current());

        drawAndTick(0);
        // Closed: no frame before this tick
        client.onTick(100);
        // Opened again well within the refresh interval: a new showing asks at once
        drawAndTick(200);

        assertEquals(List.of(REQUEST, REQUEST), connection.sent);
    }

    /**
     * Bug: asks a server without the mod; hasServerHello true without a hello
     */
    @Test
    void t236_withoutHelloNoRequestAndNoHello() {
        drawAndTick(0);

        assertEquals(List.of(), connection.sent);
        assertFalse(client.hasServerHello());

        client.onHello(HelloPayload.current());
        assertTrue(client.hasServerHello());
    }

    /**
     * Bug: the next server shows the old server's values, or the old hello still enables stat columns
     */
    @Test
    void t240_disconnectForgetsValuesAndHello() {
        client.onHello(HelloPayload.current());
        client.onStatsResponse(response(new PlayerStats(A, List.of(1L, 2L))));

        client.onDisconnect();

        assertEquals(OptionalLong.empty(), client.getStats().value(A, PLAY_TIME));
        assertEquals(OptionalLong.empty(), client.getStats().value(A, DEATHS));
        assertFalse(client.hasServerHello());
    }

    /**
     * Bug: an unknown ID from a newer server crashes the client, or shifts the values of the requested stats
     */
    @Test
    void t241_unknownStatIdHarmless() {
        client.onHello(HelloPayload.current());
        // The unknown ID first, so values read by the columns' positions land on the wrong stat
        String unknown = "minecraft.custom:minecraft.jump";

        client.onStatsResponse(new StatsResponsePayload(List.of(unknown, PLAY_TIME, DEATHS), List.of(new PlayerStats(A, List.of(9L, 1L, 2L)))));

        assertEquals(OptionalLong.of(1), client.getStats().value(A, PLAY_TIME));
        assertEquals(OptionalLong.of(2), client.getStats().value(A, DEATHS));
    }

    /**
     * Bug: hearts not reset when the list reopens, or reset on every frame
     */
    @Test
    void t277_tabViewDrawnReportsOpening() {
        // First frame ever: the list opens
        assertTrue(client.onTabViewDrawn());
        // Further frames before the next tick: still the same showing
        assertFalse(client.onTabViewDrawn());
        client.onTick(0);
        // Drawn during the previous tick: still open
        assertFalse(client.onTabViewDrawn());
        client.onTick(50);
        // A whole tick without a frame: closed
        client.onTick(100);
        assertTrue(client.onTabViewDrawn());
    }

    /**
     * Bug: a late answer from the old server fills the next server's list
     */
    @Test
    void t280_responseAfterDisconnectDropped() {
        client.onHello(HelloPayload.current());
        client.onDisconnect();

        client.onStatsResponse(response(new PlayerStats(A, List.of(1L, 2L))));

        assertEquals(OptionalLong.empty(), client.getStats().value(A, DEATHS));
    }

    /**
     * Bug: stat columns ("–" only) on a server without Scoreline or after an invalid hello, or no columns after a valid one
     */
    @Test
    void t304_statColumnsOnlyAfterValidHello() {
        assertEquals(List.of(), client.statColumns());

        client.onHello(new HelloPayload(0, REFRESH_SECONDS));
        assertEquals(List.of(), client.statColumns());

        client.onHello(HelloPayload.current());
        assertEquals(StatColumn.FIXED, client.statColumns());
    }

    /**
     * Bug: the previous server's columns shown on the next server, which may not have Scoreline
     */
    @Test
    void t305_disconnectRemovesStatColumns() {
        client.onHello(HelloPayload.current());

        client.onDisconnect();

        assertEquals(List.of(), client.statColumns());
    }
}
