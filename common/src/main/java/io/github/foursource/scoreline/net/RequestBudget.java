package io.github.foursource.scoreline.net;

/**
 * Limits how often one player's requests are answered: a burst of up to {@code capacity} requests, then one more per refill interval.
 * <p>
 * One token returns per full interval, never more than {@code capacity}. Time left over after a refill counts towards the next token. The first call sets the reference time, and a time earlier than
 * the latest one seen counts as no time passed, so any clock works, including one that starts below zero or jumps backwards.
 * <p>
 * The caller passes the current time in; the class never reads a clock. Not thread-safe: all calls for one budget must come from the same thread.
 */
public final class RequestBudget {
    /** The most tokens the budget holds; changed by {@link #setCapacity}. */
    private int capacity;
    private int tokens;
    /** The time for one token to return; changed by {@link #setRefillIntervalMillis}. */
    private long refillIntervalMillis;
    private long referenceMillis;
    private boolean started;

    /**
     * Creates a full budget.
     *
     * @param capacity the most requests allowed in a burst; at least 1
     * @param refillIntervalMillis the time for one token to return; at least 1
     * @throws IllegalArgumentException if either value is below 1
     */
    public RequestBudget(int capacity, long refillIntervalMillis) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be at least 1, was " + capacity);
        }
        if (refillIntervalMillis <= 0) {
            throw new IllegalArgumentException("refillIntervalMillis must be at least 1, was " + refillIntervalMillis);
        }

        this.capacity = capacity;
        this.tokens = capacity;
        this.refillIntervalMillis = refillIntervalMillis;
        this.started = false;
    }

    /**
     * Takes one token if one is available.
     *
     * @param nowMillis the current time from the caller's clock, in milliseconds
     * @return {@code true} if the request may be answered, {@code false} if the budget is used up; a refused request changes nothing
     */
    public boolean tryAcquire(long nowMillis) {
        // The first call sets the reference time; the budget starts full, so there is nothing to refill
        if (!started) {
            referenceMillis = nowMillis;
            started = true;
        }

        // Full intervals since the reference time; the division rounds down, so a partial interval gives nothing yet.
        // A clock that went backwards gives a negative count, which means no time passed, so it is raised to 0.
        long potentialRefills = Math.max(0, (nowMillis - referenceMillis) / refillIntervalMillis);

        // With no full interval both lines change nothing
        tokens = (int) Math.min(tokens + potentialRefills, capacity);
        // Advance by the full intervals used; the remainder counts towards the next
        // token; intervals beyond the capacity are used up too, so they are not paid out later
        referenceMillis += potentialRefills * refillIntervalMillis;

        if (tokens > 0) {
            tokens--;
            return true;
        }

        return false;
    }

    /**
     * Changes the time for one token to return. The tokens and the reference time stay, so time already passed counts towards the next token at the new interval; a shorter interval can return tokens
     * at once, never more than the capacity.
     *
     * @param refillIntervalMillis the new time for one token to return; at least 1
     * @throws IllegalArgumentException if {@code refillIntervalMillis} is below 1
     */
    public void setRefillIntervalMillis(long refillIntervalMillis) {
        if (refillIntervalMillis <= 0) {
            throw new IllegalArgumentException("refillIntervalMillis must be at least 1, was " + refillIntervalMillis);
        }
        this.refillIntervalMillis = refillIntervalMillis;
    }

    /**
     * Changes the most requests allowed in a burst. Tokens above a smaller capacity are cut at the next {@link #tryAcquire}; a larger capacity is filled by the refill, not at once.
     *
     * @param capacity the new burst size; at least 1
     * @throws IllegalArgumentException if {@code capacity} is below 1
     */
    public void setCapacity(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be at least 1, was " + capacity);
        }
        this.capacity = capacity;
    }
}
