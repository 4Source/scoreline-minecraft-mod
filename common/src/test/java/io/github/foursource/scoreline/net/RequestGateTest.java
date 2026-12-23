package io.github.foursource.scoreline.net;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

public class RequestGateTest {
    /** Differs from the default capacity on purpose, so a gate that ignores its arguments fails. */
    private static final int CAP = 3;

    /** The refresh interval the gate is built with; differs from the default on purpose, so a gate that ignores its argument fails. */
    private static final int INTERVAL = 500;

    /** The refill of {@link #INTERVAL}: 500 ms less 1 % headroom. */
    private static final long T = 495;

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID Q = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private static final String UNKNOWN = "questmod:quests_completed";
    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";

    /** A gate that knows playtime and deaths, with no player joined. */
    private static RequestGate newGate() {
        return gate(Set.of(PLAY_TIME, DEATHS), INTERVAL);
    }

    /** A gate with {@link #CAP} and the server's headroom: 1 %, at least 1 ms, that knows exactly the given IDs. */
    private static RequestGate gate(Set<String> knownStatIds, int refreshIntervalMillis) {
        return new RequestGate(knownStatIds::contains, CAP, refreshIntervalMillis, 1, 1);
    }

    /** A gate that knows playtime and deaths, with {@code P} joined. */
    private static RequestGate gateWithP() {
        RequestGate gate = newGate();
        gate.onJoin(P);
        return gate;
    }

    /** Uses up the player's whole budget at time 0 and checks that each of those requests was admitted. */
    private static void drain(RequestGate gate, UUID player) {
        for (int i = 0; i < CAP; i++) {
            assertTrue(gate.admit(player, List.of(DEATHS), 0).isPresent(), "request " + (i + 1) + " of " + CAP + " refused");
        }
    }

    /**
     * Bug: starter
     */
    @Test
    void t34_admitsKnownStats() {
        RequestGate gate = gateWithP();

        assertEquals(Optional.of(List.of(PLAY_TIME, DEATHS)), gate.admit(P, List.of(PLAY_TIME, DEATHS), 0));
    }

    /**
     * Bug: a real vanilla stat that v0.2 does not offer is passed on, because the gate checks the format instead of the known set; order lost
     */
    @Test
    void t35_dropsUnknownStatsKeepsOrder() {
        RequestGate gate = gateWithP();

        assertEquals(Optional.of(List.of(DEATHS, PLAY_TIME)), gate.admit(P, List.of(DEATHS, "minecraft.custom:minecraft.jump", PLAY_TIME), 0));
    }

    /**
     * Bug: duplicates double the response; the last occurrence is kept instead of the first
     */
    @Test
    void t36_dropsDuplicatesKeepsFirst() {
        RequestGate gate = gateWithP();

        assertEquals(Optional.of(List.of(DEATHS, PLAY_TIME)), gate.admit(P, List.of(DEATHS, PLAY_TIME, DEATHS), 0));
    }

    /**
     * Bug: budget kept after logout (map grows); request answered without a join
     */
    @Test
    void t37_answersOnlyJoinedPlayers() {
        RequestGate gate = newGate();

        // Never joined
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));

        // Joined, then left
        gate.onJoin(P);
        gate.onLeave(P);
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));

        // Joined again
        gate.onJoin(P);
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), 0));
    }

    /**
     * Bug: gate ignores the budget; budgets shared between players
     */
    @Test
    void t38_budgetPerPlayer() {
        RequestGate gate = gateWithP();
        gate.onJoin(Q);

        drain(gate, P);
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));

        // Q's budget is untouched by P's requests
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(Q, List.of(DEATHS), 0));
    }

    static Stream<Arguments> requestsWithoutKnownStats() {
        return Stream.of(
                // T-39: only unknown IDs
                Arguments.of("T-39 unknown only", List.of(UNKNOWN)),
                // T-68: no IDs at all
                Arguments.of("T-68 empty", List.of()));
    }

    /**
     * Bug: requests without a known stat (T-39: only unknown IDs; T-68: empty) bypass the budget, so a client can spam the server for free
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("requestsWithoutKnownStats")
    void t39_t68_requestsWithoutKnownStatsUseBudget(String name, List<String> requested) {
        RequestGate gate = gateWithP();

        for (int i = 0; i < CAP; i++) {
            assertEquals(Optional.of(List.of()), gate.admit(P, requested, 0));
        }

        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));
    }

    /**
     * Bug: the gate does not pass nowMillis to the budget (passes 0, or builds a new budget per call), so the budget never refills
     */
    @Test
    void t65_budgetRefillsWithTime() {
        RequestGate gate = gateWithP();

        drain(gate, P);

        // Not refilled before a full interval
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), T - 1));

        // One token back after a full interval
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), T));
    }

    /**
     * Bug: the gate filters against Protocol's IDs instead of the check it was given
     */
    @Test
    void t66_filtersAgainstGivenKnownSet() {
        RequestGate gate = gate(Set.of(DEATHS), INTERVAL);
        gate.onJoin(P);

        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(PLAY_TIME, DEATHS), 0));
    }

    /**
     * Bug: onLeave clears every player's budget
     */
    @Test
    void t67_leaveForgetsOnlyThatPlayer() {
        RequestGate gate = gateWithP();
        gate.onJoin(Q);

        gate.onLeave(P);

        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(Q, List.of(DEATHS), 0));
    }

    /**
     * Bug: invalid values fail only at the first join, inside the join event, far from where the gate was built
     */
    @ParameterizedTest(name = "capacity {0}, interval {1} -> names {2}")
    @CsvSource({ "0, 500, capacity", // capacity 0
            "3, 0, refreshIntervalMillis" // interval 0
    })
    void t69_constructorRejectsInvalidBudget(int capacity, int interval, String named) {
        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, () -> new RequestGate(Set.of(PLAY_TIME, DEATHS)::contains, capacity, interval, 1, 1));

        // Both checks throw the same type, so the message must name the parameter that broke the rule
        assertTrue(thrown.getMessage() != null && thrown.getMessage().contains(named), () -> "expected a message naming \"" + named + "\" but was: " + thrown.getMessage());
    }

    /**
     * Bug: a second join replaces the budget with a full one, so a repeated join refills it and lets the player flood the server
     */
    @Test
    void t71_secondJoinKeepsBudget() {
        RequestGate gate = gateWithP();

        drain(gate, P);

        gate.onJoin(P);

        // Still used up: the second join did not refill the budget
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));
    }

    /**
     * Bug: the gate's check missing, so a zero interval set before anyone joined fails only at a later join
     */
    @Test
    void t403_setRefreshRejectsZeroWithoutPlayers() {
        RequestGate gate = newGate();

        assertThrows(IllegalArgumentException.class, () -> gate.setRefreshIntervalMillis(0));
        // The smallest valid interval, so the check is not >= 1
        assertDoesNotThrow(() -> gate.setRefreshIntervalMillis(1));
    }

    /**
     * Bug: the share applied the wrong way round, or the headroom rounded down (150 ms -> 149)
     */
    @ParameterizedTest(name = "interval {0} ms -> refill {1} ms")
    @CsvSource({ "1000, 990", //
            "60000, 59400", //
            "150, 148", // 1.5 ms headroom, rounded up to 2
            "50, 49" // 0.5 ms headroom, rounded up to 1
    })
    void t401_refillIsIntervalLessHeadroomRoundedUp(int refreshIntervalMillis, long expectedRefillMillis) {
        RequestGate gate = gate(Set.of(PLAY_TIME, DEATHS), refreshIntervalMillis);
        gate.onJoin(P);
        drain(gate, P);

        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), expectedRefillMillis - 1));
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), expectedRefillMillis));
    }

    /**
     * Bug: the gate's refill fixed at construction, or changed only for players who join later
     */
    @Test
    void t402_changedRefillReachesJoinedAndLaterPlayers() {
        RequestGate gate = gateWithP();
        drain(gate, P);

        // 10,000 ms less 1 % headroom
        gate.setRefreshIntervalMillis(10_000);

        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 9_899));
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), 9_900));

        gate.onJoin(Q);
        drain(gate, Q);
        assertEquals(Optional.empty(), gate.admit(Q, List.of(DEATHS), 9_899));
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(Q, List.of(DEATHS), 9_900));
    }

    /**
     * Bug: a capacity change set only for players who join later, a larger one filled at once, or not checked, so a 0 fails only at the next join, inside the join event
     */
    @Test
    void t422_changedCapacityReachesJoinedAndLaterPlayers() {
        RequestGate gate = gateWithP();

        gate.setCapacity(1);

        // P's full budget of CAP is cut to the new capacity at the next request
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), 0));
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));

        gate.onJoin(Q);
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(Q, List.of(DEATHS), 0));
        assertEquals(Optional.empty(), gate.admit(Q, List.of(DEATHS), 0));

        // Larger again: P's used-up budget is not filled at once, only one token per refill (INTERVAL less 1 %)
        gate.setCapacity(CAP);
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), T - 1));
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), T));
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), T));
        // After CAP refills the budget holds the larger capacity
        for (int i = 0; i < CAP; i++) {
            assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), T + CAP * T), "request " + (i + 1) + " of " + CAP + " refused");
        }

        assertThrows(IllegalArgumentException.class, () -> gate.setCapacity(0));
        // With no player joined no budget rejects the 0, so only the gate's own check stops it before the next join fails
        assertThrows(IllegalArgumentException.class, () -> newGate().setCapacity(0));
    }

    /**
     * Bug: a headroom of 100 % or more, a negative headroom slowing the refill, or a minimum headroom of 0; a valid bound rejected
     */
    @Test
    void t423_headroomAndMinimumRefillChecked() {
        Predicate<String> known = Set.of(PLAY_TIME, DEATHS)::contains;
        assertAll(() -> assertThrows(IllegalArgumentException.class, () -> new RequestGate(known, CAP, INTERVAL, -1, 1)),
                () -> assertThrows(IllegalArgumentException.class, () -> new RequestGate(known, CAP, INTERVAL, 100, 1)),
                () -> assertThrows(IllegalArgumentException.class, () -> new RequestGate(known, CAP, INTERVAL, 1, 0)), () -> assertDoesNotThrow(() -> new RequestGate(known, CAP, INTERVAL, 0, 1)),
                () -> assertDoesNotThrow(() -> new RequestGate(known, CAP, INTERVAL, 99, 1)));
    }

    /**
     * Bug: the headroom subtracted twice or added, the minimum headroom ignored or used as the minimum refill, or a headroom as long as the interval giving a refill of 0
     */
    @ParameterizedTest(name = "interval {0}, headroom {1} %, minimum {2} -> refill {3} ms")
    @CsvSource({ "500, 0, 1, 499", // no share: the minimum headroom still applies
            "500, 99, 1, 5", // 1 % of the interval left
            "1000, 1, 20, 980", // a minimum above the share wins
            "10, 1, 20, 1", // a headroom longer than the interval leaves the shortest refill
            "1, 1, 1, 1" // a headroom as long as the interval, too
    })
    void t423_refillFollowsHeadroomAndMinimum(int interval, int headroomPercent, int minHeadroomMillis, long expectedRefillMillis) {
        RequestGate gate = new RequestGate(Set.of(PLAY_TIME, DEATHS)::contains, CAP, interval, headroomPercent, minHeadroomMillis);
        gate.onJoin(P);
        drain(gate, P);

        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), expectedRefillMillis - 1));
        assertEquals(Optional.of(List.of(DEATHS)), gate.admit(P, List.of(DEATHS), expectedRefillMillis));
    }

    /**
     * Bug: a second budget beside that of the stats requests, so a client gets twice as many answers
     */
    @Test
    void t697_tryAcquireSpendsTheRequestsBudget() {
        RequestGate gate = gateWithP();
        for (int i = 0; i < CAP; i++) {
            assertTrue(gate.tryAcquire(P, 0), "call " + (i + 1) + " of " + CAP + " refused");
        }

        assertFalse(gate.tryAcquire(P, 0));
        assertEquals(Optional.empty(), gate.admit(P, List.of(DEATHS), 0));
        // The time reaches the budget: one request is back after the refill
        assertTrue(gate.tryAcquire(P, T));
    }

    /**
     * Bug: an exception, or an unlimited budget, for a player who has not joined or has left
     */
    @Test
    void t697_tryAcquireRefusesAPlayerWhoIsNotJoined() {
        RequestGate gate = gateWithP();

        assertFalse(gate.tryAcquire(Q, 0));
        gate.onLeave(P);
        assertFalse(gate.tryAcquire(P, 0));
    }
}
