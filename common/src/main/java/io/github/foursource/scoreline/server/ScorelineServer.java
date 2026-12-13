package io.github.foursource.scoreline.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.ScorelineCommon;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.RequestGate;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.PlayerStats;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;
import net.minecraft.stats.Stat;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * The server side of the protocol: greets players that have the mod and answers their stats requests.
 * <p>
 * One instance lives for one running server; the loader module creates it when the server starts and drops it when the server stops, so a new singleplayer world starts with fresh budgets. The loader
 * module forwards its events here, and every method runs on the server thread, where reading player stats is safe.
 *
 * @param <P> how the loader represents a player, for example {@code ServerPlayer}; only passed back to {@link GameServer}.
 */
public class ScorelineServer<P> {
    /** How much faster than the refresh interval a request returns to a player's budget, in percent (spec, Server rules). */
    private static final int BUDGET_HEADROOM_PERCENT = 1;

    /** The smallest headroom (Server rules: at least 1 ms), so a request returns faster than the interval also where 1 % rounds to nothing. */
    private static final int MIN_HEADROOM_MILLIS = 1;

    /** Decides which requests are answered: joined players only, within their budget, and only known stat IDs. */
    private final RequestGate requestGate;

    /** The stats asked for so far, by ID; at most as many as the game has. Used on the server thread only, as everything here. */
    private final Map<String, Stat<?>> stats = new HashMap<>();
    /** The running game server. */
    private final GameServer<P> server;
    /** The server's settings. */
    private final ServerSettings settings;

    /**
     * Creates the server side with no player joined yet. The stats it answers are playtime and deaths.
     * <p>
     * It does not listen to the settings itself: the loader adds {@link #onRefreshIntervalChanged} and {@link #onBudgetCapacityChanged} as listeners, so building a server in a test has no side
     * effect.
     *
     * @param server the running game server, as the loader sees it
     * @param settings the server's settings, already loaded
     */
    public ScorelineServer(GameServer<P> server, ServerSettings settings) {
        this.requestGate = new RequestGate(id -> statOf(id).isPresent(), settings.get(ServerSettings.BUDGET_CAPACITY), settings.get(ServerSettings.REFRESH_INTERVAL), BUDGET_HEADROOM_PERCENT,
                MIN_HEADROOM_MILLIS);
        this.server = server;
        this.settings = settings;
    }

    /**
     * Registers a player who logged in, and sends the hello if their client has the mod.
     * <p>
     * Called at login, after the configuration phase, so the client's channels are already known.
     *
     * @param player the player who logged in
     */
    public void onJoin(P player) {
        ScorelineCommon.NET_LOG.debug("Player {} joined the server", server.getUUIDOf(player));
        requestGate.onJoin(server.getUUIDOf(player));

        // A vanilla client does not know the channel, and NeoForge refuses to send on it
        if (server.checkPlayerHasChannel(player, HelloPayload.TYPE)) {
            server.sendTo(player, new HelloPayload(Protocol.VERSION, settings.get(ServerSettings.REFRESH_INTERVAL)));
        }
    }

    /**
     * Forgets a player who logged out, so a request that arrives after the logout is refused.
     *
     * @param player the player who logged out
     */
    public void onLeave(P player) {
        ScorelineCommon.NET_LOG.debug("Player {} left the server", server.getUUIDOf(player));
        requestGate.onLeave(server.getUUIDOf(player));
    }

    /**
     * Decides what a player gets back for a stats request.
     * <p>
     * Returns the payload instead of sending it; the caller sends it back to the requester. A requester whose client lacks the response channel gets nothing: Scoreline's payloads are optional, so
     * NeoForge accepts a request from any client, also from one that could not receive the response.
     *
     * @param requester the player who sent the request
     * @param ids the stat IDs in the request, in the order the client wants them
     * @param nowMillis the current time in milliseconds; passed in so the time source stays with the caller
     * @return the response, with one row per online player and one value per admitted stat ID; empty if nothing is sent: the requester's client lacks the response channel, the request was refused, or
     * none of its IDs is known
     */
    public Optional<StatsResponsePayload> onStatsRequest(P requester, List<String> ids, long nowMillis) {
        ScorelineCommon.PAYLOAD_LOG.debug("Server received: stats_request requester={} now={}ms statIDs={}", server.getUUIDOf(requester), nowMillis, ids);

        // A client without the channel cannot receive the response (a modified client: NeoForge lets
        // optional payloads in from any client); answer nothing and spend none of its budget
        if (!server.checkPlayerHasChannel(requester, StatsResponsePayload.TYPE)) {
            ScorelineCommon.NET_LOG.debug("Server: requester={} now={}ms stats_request was rejected as the requester lacks the response channel", server.getUUIDOf(requester), nowMillis);
            return Optional.empty();
        }

        // Refused: the player has not joined, or their budget is used up
        Optional<List<String>> admitted = requestGate.admit(server.getUUIDOf(requester), ids, nowMillis);
        if (admitted.isEmpty()) {
            ScorelineCommon.NET_LOG.debug("Server: requester={} now={}ms stats_request was rejected as the requester is not on the server or has used up their budget", server.getUUIDOf(requester),
                    nowMillis);
            return Optional.empty();
        }

        // Unknown IDs are ignored (spec, Networking); with none left there is nothing to answer
        List<String> statIds = admitted.get();
        if (statIds.isEmpty()) {
            ScorelineCommon.NET_LOG.debug("Server: requester={} now={}ms stats_request was rejected as none of the requested stat IDs is supported by the server", server.getUUIDOf(requester),
                    nowMillis);
            return Optional.empty();
        }

        // Every online player, the requester included, so the response is never without rows
        List<P> online = server.getOnlinePlayers();

        // The gate only lets known IDs through, so each is found
        List<Stat<?>> requested = new ArrayList<>(statIds.size());
        for (String id : statIds) {
            requested.add(statOf(id).orElseThrow());
        }

        List<PlayerStats> playerStats = new ArrayList<>(online.size());
        for (P player : online) {
            List<Long> values = new ArrayList<>(statIds.size());
            // Same order as statIds, which the payload requires
            for (Stat<?> stat : requested) {
                values.add((long) server.getStatValueOf(player, stat));
            }
            playerStats.add(new PlayerStats(server.getUUIDOf(player), values));
        }

        return Optional.of(new StatsResponsePayload(statIds, playerStats));
    }

    /**
     * Applies a new refresh interval: first to the request gate, for joined players and later ones, then sends the new hello to every online player whose client has the hello channel.
     * <p>
     * The refill changes first, so a client that follows a shorter interval at once is never refused. Called on the server thread after the setting changed.
     */
    public void onRefreshIntervalChanged() {
        int refreshInterval = settings.get(ServerSettings.REFRESH_INTERVAL);
        requestGate.setRefreshIntervalMillis(refreshInterval);

        for (P player : server.getOnlinePlayers()) {
            // A vanilla client does not know the channel, and NeoForge refuses to send on it
            if (server.checkPlayerHasChannel(player, HelloPayload.TYPE)) {
                server.sendTo(player, new HelloPayload(Protocol.VERSION, refreshInterval));
            }
        }
    }

    /**
     * Applies a new burst size to the request gate, for joined players and later ones. Sends no hello: the hello carries only the interval. Called on the server thread after the setting changed.
     */
    public void onBudgetCapacityChanged() {
        requestGate.setCapacity(settings.get(ServerSettings.BUDGET_CAPACITY));
    }

    /**
     * The stat with an ID, checked and looked up only the first time it is asked for. An unknown ID is not kept, so a client cannot fill the memory with made-up ones.
     *
     * @param id an ID from a request
     * @return the stat, or empty if the server cannot answer the ID
     */
    private Optional<Stat<?>> statOf(String id) {
        return Optional.ofNullable(stats.computeIfAbsent(id, ScorelineServer::lookUp));
    }

    /**
     * Looks a stat up by its ID, as the game names it.
     *
     * @param id an ID from a request
     * @return the stat, or {@code null} for a malformed ID, an unknown one, a criterion that is no stat, or an alias whose name differs from {@code id}
     */
    private static @Nullable Stat<?> lookUp(String id) {
        if (UniqueStatListSetting.isValidStatId(id)) {
            Optional<ObjectiveCriteria> criterion = ObjectiveCriteria.byName(id);
            if (criterion.isPresent() && criterion.get() instanceof Stat<?> stat && stat.getName().equals(id)) {
                return stat;
            }
        }
        return null;
    }
}
