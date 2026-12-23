package io.github.foursource.scoreline.net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Decides on the server which stats request is answered, and with which stats.
 * <p>
 * Each joined player has their own {@link RequestBudget}; a request is answered only while the budget has a token left. Of the requested stat IDs, only the known ones are answered, in request order
 * and without duplicates; unknown IDs are ignored, as the spec's server rules ask.
 * <p>
 * A player who leaves is forgotten, so the map does not grow with every session. A reconnect therefore starts with a full budget; this is accepted, because a login costs the server far more than the
 * requests it gains.
 */
public class RequestGate {
    /** Whether the server can answer a stat ID; requested IDs it refuses are dropped. */
    private final Predicate<String> isKnownStat;

    /** The burst size of each player's budget. */
    private int capacity;

    /** The time for one token of each player's budget to return: the refresh interval less the headroom. */
    private long refillIntervalMillis;

    /** The share of the refresh interval, in percent, by which the refill is faster than the interval. */
    private final long headroomPercent;

    /** The smallest headroom, so a request returns faster than the interval also where the share would round to nothing. */
    private final long minHeadroomMillis;

    /** The budget of each joined player; a player without an entry is not joined. */
    private final Map<UUID, RequestBudget> players;

    /**
     * Creates a gate with no player joined.
     * <p>
     * The refill of each budget is the refresh interval less a headroom: {@code headroomPercent} of the interval, rounded up to whole milliseconds, and at least {@code minHeadroomMillis}. A client
     * asks at most once per interval, so a refill slightly faster than that gives back the burst while TAB stays held. A headroom as long as the interval or longer leaves a refill of 1 ms, the
     * shortest the budget takes.
     *
     * @param isKnownStat whether the server can answer a stat ID; asked for each requested ID
     * @param capacity the most requests a player may send in a burst; at least 1
     * @param refreshIntervalMillis the interval the server announces in the hello; at least 1
     * @param headroomPercent how much faster than the interval a request returns, in percent; from 0 to 99
     * @param minHeadroomMillis the smallest headroom; at least 1
     * @throws IllegalArgumentException if a value is outside its range
     */
    public RequestGate(Predicate<String> isKnownStat, int capacity, long refreshIntervalMillis, long headroomPercent, long minHeadroomMillis) {
        // Checked here, not at the first join, so a wrong value fails where the gate is built and not inside the join event
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be at least 1, was " + capacity);
        }
        if (refreshIntervalMillis <= 0) {
            throw new IllegalArgumentException("refreshIntervalMillis must be at least 1, was " + refreshIntervalMillis);
        }
        if (minHeadroomMillis <= 0) {
            throw new IllegalArgumentException("minHeadroomMillis must be at least 1, was " + minHeadroomMillis);
        }
        if (headroomPercent < 0 || headroomPercent >= 100) {
            throw new IllegalArgumentException("headroomPercent must be in the range of [0, 100), was " + headroomPercent);
        }

        this.isKnownStat = isKnownStat;
        this.capacity = capacity;
        this.refillIntervalMillis = computeRefillIntervalMillis(refreshIntervalMillis, headroomPercent, minHeadroomMillis);
        this.headroomPercent = headroomPercent;
        this.minHeadroomMillis = minHeadroomMillis;
        this.players = new HashMap<>();
    }

    /**
     * Registers a player who joined the server, with a full budget.
     * <p>
     * A player who is already joined keeps the budget they have, so a join reported twice cannot refill it.
     *
     * @param player the UUID of the player who joined
     */
    public void onJoin(UUID player) {
        // A second join must not replace a used-up budget with a full one
        players.putIfAbsent(player, new RequestBudget(capacity, refillIntervalMillis));
    }

    /**
     * Forgets a player who left the server, together with their budget. Requests from that player are refused until they join again.
     *
     * @param player the UUID of the player who left; a player who is not joined is ignored
     */
    public void onLeave(UUID player) {
        players.remove(player);
    }

    /**
     * Decides whether a request is answered, and with which stats.
     * <p>
     * The budget is checked first, so every admitted request uses a token, even one whose IDs are all unknown or that holds no ID at all. Otherwise a client could send such requests for free.
     *
     * @param player the UUID of the player who sent the request
     * @param requested the stat IDs in the request, in the order the client wants them; not changed
     * @param nowMillis the current time from the caller's clock, in milliseconds
     * @return empty if the request is refused (the player is not joined, or their budget is used up); otherwise the known IDs of {@code requested} in request order without duplicates, as an immutable
     * list that is empty if none is known
     */
    public Optional<List<String>> admit(UUID player, List<String> requested, long nowMillis) {
        // Budget before filtering, so a request with no known ID still costs a token
        if (!tryAcquire(player, nowMillis)) {
            return Optional.empty();
        }

        // A new list instead of removing from the request: the caller's list may be immutable, and must not change
        Set<String> seen = new HashSet<>();
        List<String> admitted = new ArrayList<>();
        for (String id : requested) {
            // contains first, so only known IDs are remembered; seen.add is false for a repeat, so the first occurrence keeps its place
            if (isKnownStat.test(id) && seen.add(id)) {
                admitted.add(id);
            }
        }

        return Optional.of(List.copyOf(admitted));
    }

    /**
     * Spends one request of a joined player's budget, for something else the player makes the server do, such as sending the hello again.
     *
     * @param player the UUID of the player
     * @param nowMillis the current time from the caller's clock, in milliseconds
     * @return whether a request was left; false when the budget is used up or the player has not joined
     */
    public boolean tryAcquire(UUID player, long nowMillis) {
        RequestBudget budget = players.get(player);

        // No entry: the player never joined, or has left; a request can still arrive after the leave, because packets are handled after the logout event
        if (budget == null) {
            return false;
        }

        return budget.tryAcquire(nowMillis);
    }

    /**
     * Changes the refresh interval the refill follows, for every joined player and every player who joins later.
     * <p>
     * Each budget keeps its tokens and its reference time, so time already passed counts towards the next token at the new refill.
     *
     * @param refreshIntervalMillis the new interval the server announces; at least 1
     * @throws IllegalArgumentException if {@code refreshIntervalMillis} is below 1; checked here and not at the next join, which would fail inside the join event
     */
    public void setRefreshIntervalMillis(long refreshIntervalMillis) {
        if (refreshIntervalMillis <= 0) {
            throw new IllegalArgumentException("refreshIntervalMillis must be at least 1, was " + refreshIntervalMillis);
        }
        refillIntervalMillis = computeRefillIntervalMillis(refreshIntervalMillis, headroomPercent, minHeadroomMillis);

        for (RequestBudget playerBudget : players.values()) {
            playerBudget.setRefillIntervalMillis(refillIntervalMillis);
        }
    }

    /**
     * Changes the burst size for every joined player and every player who joins later.
     * <p>
     * A smaller capacity takes effect at the player's next request; a larger one fills up over time, as the refill returns tokens.
     *
     * @param capacity the most requests a player may send in a burst; at least 1
     * @throws IllegalArgumentException if {@code capacity} is below 1
     */
    public void setCapacity(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be at least 1, was " + capacity);
        }
        this.capacity = capacity;

        for (RequestBudget playerBudget : players.values()) {
            playerBudget.setCapacity(capacity);
        }
    }

    /** The refill for a refresh interval: the interval less the headroom, at least 1 ms; see the constructor. */
    private static long computeRefillIntervalMillis(long refreshIntervalMillis, long headroomPercent, long minHeadroomMillis) {
        long headroomMillis = Math.max(Math.ceilDiv(Math.multiplyExact(refreshIntervalMillis, headroomPercent), 100), minHeadroomMillis);
        return Math.max(refreshIntervalMillis - headroomMillis, 1);
    }
}
