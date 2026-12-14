package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.net.payload.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;

public class ClientStatsTest {
    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    /**
     * Bug: values matched to the wrong stat or player; an unknown player gives a value
     */
    @Test
    void t237_valueOfPlayerAndStat() {
        ClientStats stats = new ClientStats();

        stats.onResponse(new StatsResponsePayload(List.of(PLAY_TIME, DEATHS), List.of(new PlayerStats(A, List.of(1L, 2L)), new PlayerStats(B, List.of(3L, 4L)))));

        assertEquals(OptionalLong.of(2), stats.value(A, DEATHS));
        assertEquals(OptionalLong.of(3), stats.value(B, PLAY_TIME));
        assertEquals(OptionalLong.empty(), stats.value(C, DEATHS));
    }

    /**
     * Bug: values matched by their position in the columns instead of by stat ID
     */
    @Test
    void t238_valuesMatchedById() {
        ClientStats stats = new ClientStats();

        // The server's order, not the columns' order
        stats.onResponse(new StatsResponsePayload(List.of(DEATHS, PLAY_TIME), List.of(new PlayerStats(A, List.of(7L, 72_000L)))));

        assertEquals(OptionalLong.of(72_000), stats.value(A, PLAY_TIME));
        assertEquals(OptionalLong.of(7), stats.value(A, DEATHS));
    }

    /**
     * Bug: a known player without a value for this stat (a server that answered fewer stats) throws or gives 0 instead of "–"
     */
    @Test
    void t281_knownPlayerMissingStatIsEmpty() {
        ClientStats stats = new ClientStats();

        stats.onResponse(new StatsResponsePayload(List.of(PLAY_TIME), List.of(new PlayerStats(A, List.of(72_000L)))));

        assertEquals(OptionalLong.of(72_000), stats.value(A, PLAY_TIME));
        assertEquals(OptionalLong.empty(), stats.value(A, DEATHS));
    }

    /**
     * Bug: players who left are kept; a new response does not replace an old value
     */
    @Test
    void t239_responseReplacesTable() {
        ClientStats stats = new ClientStats();
        stats.onResponse(new StatsResponsePayload(List.of(PLAY_TIME, DEATHS), List.of(new PlayerStats(A, List.of(1L, 2L)), new PlayerStats(B, List.of(3L, 4L)))));

        // A new UUID object with the same value, so a comparison with == instead of equals fails
        UUID sameAsA = UUID.fromString(A.toString());
        stats.onResponse(new StatsResponsePayload(List.of(PLAY_TIME, DEATHS), List.of(new PlayerStats(sameAsA, List.of(5L, 6L)))));

        assertEquals(OptionalLong.of(6), stats.value(A, DEATHS));
        assertEquals(OptionalLong.empty(), stats.value(B, DEATHS));
    }

    /**
     * Bug: the number reserved for "no value" shown as a number, or its neighbour taken for it
     */
    @Test
    void t682_noValueIsEmpty() {
        ClientStats stats = new ClientStats();

        stats.onResponse(new StatsResponsePayload(List.of("questmod:done", "questmod:balance"), List.of(new PlayerStats(A, List.of(StatDefinition.NO_VALUE, Long.MIN_VALUE + 1)))));

        assertEquals(OptionalLong.empty(), stats.value(A, "questmod:done"));
        assertEquals(OptionalLong.of(Long.MIN_VALUE + 1), stats.value(A, "questmod:balance"));
    }
}
