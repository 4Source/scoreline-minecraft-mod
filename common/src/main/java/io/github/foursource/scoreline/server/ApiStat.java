package io.github.foursource.scoreline.server;

import java.util.List;
import java.util.function.LongSupplier;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;

/**
 * A stat another mod defined: a general one, or one about a single item, block or mob. A definition about several objects has one of these for each object that was asked for, and they share its
 * {@link ProvidedDefinition}.
 * <p>
 * The values come from the other mod's code. When that throws, the definition is switched off, and all its stats answer {@link StatDefinition#NO_VALUE} until the server restarts.
 *
 * @param <P> how the loader represents a player, as in {@link GameServer}
 * @param server the running game server, which calls the mod's value function
 * @param id the ID a request names the stat by; for a stat about an object not the definition's ID, but made from that and the object's name
 * @param provided the definition, and whether it is switched off
 * @param object the item, block or entity type the stat is about, or {@code null} for a general stat
 * @param nanoTime the clock that measures how long the mod's code takes, in nanoseconds
 */
public record ApiStat<P>(GameServer<P> server, String id, ProvidedDefinition provided, @Nullable Object object, LongSupplier nanoTime) implements ServerStat<P> {

    @Override
    public StatKind kind() {
        return provided.definition().kind();
    }

    @Override
    public void fillColumn(List<P> players, int column, Long[][] rows) {
        long start = nanoTime.getAsLong();
        for (int i = 0; i < players.size(); i++) {
            rows[i][column] = valueOf(players.get(i));
        }
        // One measurement for all players, because the limit is for the whole answer
        long duration = nanoTime.getAsLong() - start;
        if (!provided.isSwitchedOff()) {
            provided.onAnswered(id, duration);
        }
    }

    /**
     * Asks the mod for one player's value, and switches the definition off when that fails. The players after this one then get no value either, as each call checks the switch first.
     *
     * @param player the player
     * @return the value, or {@link StatDefinition#NO_VALUE} if the player has none or the definition is switched off
     */
    private long valueOf(P player) {
        if (provided.isSwitchedOff()) {
            return StatDefinition.NO_VALUE;
        }
        try {
            // The errors caught are those a mod can cause: built for another version of something, a failed check of its own, a call to itself without end. Any other, such as running out of memory, is
            // the server's own trouble and must not be blamed on the mod
            return server.getApiValueOf(player, provided.definition(), object);
        }
        catch (Exception | LinkageError | AssertionError | StackOverflowError e) {
            provided.switchOff(id, e);
            return StatDefinition.NO_VALUE;
        }
    }
}
