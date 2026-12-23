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
     * Writes this stat's value of each player into that player's row.
     * <p>
     * It takes all players at once, not one per call, so the time a stat needs for an answer is a single measurement.
     *
     * @param players the players to read
     * @param column this stat's place in every row
     * @param rows one row of values per player, in the order of {@code players}: {@code rows[i]} belongs to {@code players.get(i)}; only {@code rows[i][column]} is written
     */
    void fillColumn(List<P> players, int column, Long[][] rows);
}
