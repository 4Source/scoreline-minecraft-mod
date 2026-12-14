package io.github.foursource.scoreline.client;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.net.payload.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;

/**
 * The latest stat values the server sent, per player and stat: what the TAB view shows in its stat columns.
 * <p>
 * The server answers every request for all online players, so each response replaces the whole table; players who left disappear with the next response.
 */
public class ClientStats {
    /** Player UUID → stat ID → value, as in the last response. Empty before the first response and after {@link #clear()}. */
    private Map<UUID, Map<String, Long>> entries;

    /** Creates an empty table: every value is unknown until the first response. */
    public ClientStats() {
        entries = new HashMap<>();
    }

    /**
     * Replaces the table with the server's latest answer.
     * <p>
     * Values are stored under the stat IDs the response names, in the response's order, so a server that orders its stats differently, or sends one the client did not ask for, cannot shift a value to
     * the wrong column.
     *
     * @param response the server's answer: one row per online player, with one value per stat ID; the payload guarantees that each row has as many values as there are IDs
     */
    public void onResponse(StatsResponsePayload response) {
        // A new table instead of updating the old one: players missing from the response have left the server
        entries = new HashMap<>();
        for (PlayerStats player : response.players()) {
            Map<String, Long> playerEntries = entries.computeIfAbsent(player.player(), k -> new HashMap<>());

            for (int i = 0; i < response.statIds().size(); i++) {
                playerEntries.put(response.statIds().get(i), player.values().get(i));
            }
        }
    }

    /**
     * The latest value of one stat of one player.
     *
     * @param player the player's UUID
     * @param statId the stat's ID as the protocol carries it, for example {@code minecraft.custom:minecraft.deaths}
     * @return the value, or empty if the last response had no value for this player and stat (no response yet, the player joined since, or the server did not send this stat), or if it said that the
     * player has none; the TAB view then shows "–"
     */
    public OptionalLong value(UUID player, String statId) {
        Long stat = entries.getOrDefault(player, Map.of()).get(statId);
        if (stat == null) {
            return OptionalLong.empty();
        }
        // A number reserved for "no value": a response has one value per player and stat and cannot leave one out
        if (stat == StatDefinition.NO_VALUE) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(stat);
    }

    /** Forgets every value, so the next server starts with an empty list instead of the last server's values. */
    public void clear() {
        entries.clear();
    }
}
