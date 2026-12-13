package io.github.foursource.scoreline.client;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;

/**
 * Looking up one value, which the TAB view does once per player and stat column every frame.
 * <p>
 * In the game the table's keys come from a decoded response, while the view asks with its own player IDs and the constant stat IDs of its columns: equal, but not the same objects. The setup builds
 * the keys the same way, so a lookup compares contents as in the game.
 */
@State(Scope.Thread)
public class ClientStatsBenchmark {
    private static final int PLAYERS = 50;

    private ClientStats typical;
    private ClientStats largest;
    private UUID player;
    private String largestStatId;

    @Setup
    public void setUp() {
        typical = table(List.of("minecraft.custom:minecraft.play_time", "minecraft.custom:minecraft.deaths"));

        List<String> manyIds = new ArrayList<>(Protocol.MAX_STAT_IDS);
        for (int i = 0; i < Protocol.MAX_STAT_IDS; i++) {
            manyIds.add("minecraft.custom:minecraft.stat_" + i);
        }
        largest = table(manyIds);
        largestStatId = "minecraft.custom:minecraft.stat_" + (Protocol.MAX_STAT_IDS - 1);

        // The view's own ID object for a player the response named
        player = new UUID(0, PLAYERS / 2);
        if (largest.value(player, largestStatId).isEmpty()) {
            throw new IllegalStateException("the looked-up value should be in the largest table");
        }
    }

    /** A table filled from a response for {@link #PLAYERS} players, with keys that are copies of the IDs, as decoding makes them. */
    private static ClientStats table(List<String> statIds) {
        List<String> decodedIds = statIds.stream().map(String::new).toList();
        List<PlayerStats> rows = new ArrayList<>(PLAYERS);
        for (int i = 0; i < PLAYERS; i++) {
            List<Long> values = new ArrayList<>(statIds.size());
            for (int s = 0; s < statIds.size(); s++) {
                values.add(72_000L + i + s);
            }
            rows.add(new PlayerStats(new UUID(0, i), values));
        }
        ClientStats stats = new ClientStats();
        stats.onResponse(new StatsResponsePayload(decodedIds, rows));
        return stats;
    }

    // B-09: a copy or a boxed value per lookup beyond the OptionalLong, for example the player's map copied or the values streamed
    @Benchmark
    public OptionalLong b09_valueTypical() {
        return typical.value(player, "minecraft.custom:minecraft.deaths");
    }

    // B-10: a lookup that scans the player's stats or the table, so its cost grows with players × stats
    @Benchmark
    public OptionalLong b10_valueLargestTable() {
        return largest.value(player, largestStatId);
    }
}
