package io.github.foursource.scoreline.server;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatDefinition;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.stats.Stat;

/**
 * The running game server as the loader sees it: everything {@link ScorelineServer} needs from the game.
 *
 * @param <P> how the loader represents a player, for example {@code ServerPlayer}; {@link ScorelineServer} only passes it back to these methods
 */
public interface GameServer<P> {
    /**
     * Returns every player online now.
     *
     * @return the online players, in the server's order; the server's own list, not a copy, so callers do not change it
     */
    List<P> getOnlinePlayers();

    /**
     * Returns a player's UUID.
     *
     * @param player the player
     * @return the player's UUID
     */
    UUID getUUIDOf(P player);

    /**
     * Checks whether a player's client can receive a payload type.
     *
     * @param player the player
     * @param type the payload type to check
     * @return {@code true} if the player's client registered the channel for {@code type}; {@code false} for a client without the channel
     */
    boolean checkPlayerHasChannel(P player, CustomPacketPayload.Type<?> type);

    /**
     * Sends a payload to a player's client.
     * <p>
     * The caller checks {@link #checkPlayerHasChannel} first.
     *
     * @param player the player to send to
     * @param payload the payload to send
     */
    void sendTo(P player, CustomPacketPayload payload);

    /**
     * Returns a player's current value of a statistic.
     *
     * @param player the player
     * @param stat the statistic, as resolved from its stat ID
     * @return the value as the game counts it
     */
    int getStatValueOf(P player, Stat<?> stat);

    /**
     * Returns a player's current value of a stat another mod defined. Runs that mod's code, so it can throw anything.
     *
     * @param player the player
     * @param definition the stat's definition
     * @param object the item, block or entity type to get the value for, which must fit what the definition is about; {@code null} for a general stat
     * @return the value, or {@link StatDefinition#NO_VALUE} if the player has none
     */
    long getApiValueOf(P player, StatDefinition definition, @Nullable Object object);

    /**
     * Gives the language a player's client reports.
     *
     * @param player the player
     * @return the language code, for example {@code de_de}; any text of at most 16 characters, as the client sends it
     */
    String getLanguageOf(P player);
}
