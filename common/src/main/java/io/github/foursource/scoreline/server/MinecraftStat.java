package io.github.foursource.scoreline.server;

import java.util.List;

import io.github.foursource.scoreline.api.StatKind;
import net.minecraft.stats.Stat;

/**
 * A stat Minecraft counts itself, those that other mods add to Minecraft's statistics included.
 *
 * @param <P> how the loader represents a player, as in {@link GameServer}
 * @param server the running game server, which reads the values
 * @param stat the stat as the game knows it
 */
public record MinecraftStat<P>(GameServer<P> server, Stat<?> stat) implements ServerStat<P> {
    /** The stats the game sets back to 0, at a death or after sleeping; all others count as only rising. */
    private static final List<String> GAUGES = List.of("minecraft.custom:minecraft.time_since_death", "minecraft.custom:minecraft.time_since_rest");

    @Override
    public String id() {
        return stat.getName();
    }

    @Override
    public StatKind kind() {
        if (GAUGES.contains(stat.getName())) {
            return StatKind.GAUGE;
        }
        else {
            return StatKind.COUNTER;
        }
    }

    @Override
    public void fillColumn(List<P> players, int column, Long[][] rows) {
        for (int i = 0; i < players.size(); i++) {
            rows[i][column] = (long) server.getStatValueOf(players.get(i), stat);
        }
    }
}
