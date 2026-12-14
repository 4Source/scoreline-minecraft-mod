package io.github.foursource.scoreline.server;

import java.util.List;

import io.github.foursource.scoreline.api.StatKind;

/**
 * One stat the server can answer, whether Minecraft counts it or another mod defines it. {@link ServerStats} finds it by its ID.
 *
 * @param <P> how the loader represents a player, as in {@link GameServer}
 */
public interface ServerStat<P> {
    /**
     * Returns the ID a request names the stat by.
     *
     * @return the ID, for example {@code minecraft.custom:minecraft.deaths} or {@code questmod:quests_completed}
     */
    String id();

    /**
     * Tells how the value changes over time.
     *
     * @return the kind
     */
    StatKind kind();

    /**
     * Adds this stat's value of each player to the end of that player's row. Called for one stat after the other, it fills the rows in the order of the stats.
     * <p>
     * It takes all players at once, not one per call, so the time a stat needs for an answer is a single measurement.
     *
     * @param players the players to read
     * @param rows one list of values per player, in the order of {@code players}: {@code rows.get(i)} belongs to {@code players.get(i)}; each gains exactly one value
     */
    void appendValues(List<P> players, List<List<Long>> rows);
}
