package io.github.foursource.scoreline.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import io.github.foursource.scoreline.ScorelineCommon;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.RequestGate;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;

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

    /** The running game server. */
    private final GameServer<P> server;
    /** The server's settings. */
    private final ServerSettings settings;
    /** Every stat the server can answer, Minecraft's and those of other mods. */
    private final ServerStats<P> stats;
    /** The stats other mods define, in each player's language, for the hello. */
    private final TranslatedStats translatedStats;

    /** What each player's client has from the last hello, by UUID; a player without an entry has had none. */
    private final Map<UUID, HelloTexts> helloTexts;

    /**
     * The stats' texts a client has.
     *
     * @param language the language the client reported
     * @param descriptions the descriptions in it, kept because looking for a language no mod has means searching every pack again
     */
    private record HelloTexts(String language, List<StatDescription> descriptions) {}

    /**
     * Creates the server side with no player joined yet.
     * <p>
     * It does not listen to the settings itself: the loader adds {@link #onRefreshIntervalChanged} and {@link #onBudgetCapacityChanged} as listeners, so building a server in a test has no side
     * effect.
     *
     * @param server the running game server, as the loader sees it
     * @param settings the server's settings, already loaded
     * @param stats the stats it answers
     * @param translatedStats the API stats in each player's language, for the hello
     */
    public ScorelineServer(GameServer<P> server, ServerSettings settings, ServerStats<P> stats, TranslatedStats translatedStats) {
        this.requestGate = new RequestGate(id -> stats.find(id).isPresent(), settings.get(ServerSettings.BUDGET_CAPACITY), settings.get(ServerSettings.REFRESH_INTERVAL), BUDGET_HEADROOM_PERCENT,
                MIN_HEADROOM_MILLIS);
        this.server = server;
        this.settings = settings;
        this.stats = stats;
        this.translatedStats = translatedStats;
        this.helloTexts = new HashMap<>();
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
            sendHello(player);
        }
    }

    /**
     * Forgets a player who logged out, so a request that arrives after the logout is refused, and forgets the texts of their hello.
     *
     * @param player the player who logged out
     */
    public void onLeave(P player) {
        UUID uuid = server.getUUIDOf(player);
        ScorelineCommon.NET_LOG.debug("Player {} left the server", uuid);
        requestGate.onLeave(uuid);
        helloTexts.remove(uuid);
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
        // A copy: the stats run mods' code, which could kick a player and so change the game's own list while it is read
        List<P> online = List.copyOf(server.getOnlinePlayers());

        // The gate only lets known IDs through, so each is found
        List<ServerStat<P>> requested = new ArrayList<>(statIds.size());
        for (String id : statIds) {
            requested.add(stats.find(id).orElseThrow());
        }

        // One row per player, in the order of online. Made one by one: new Long[players][stats] took about 40 % longer for the largest request
        Long[][] rows = new Long[online.size()][];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = new Long[requested.size()];
        }

        // Each stat fills the column of its place in statIds, whose order the payload requires
        for (int column = 0; column < requested.size(); column++) {
            requested.get(column).fillColumn(online, column, rows);
        }

        List<PlayerStats> playerStats = new ArrayList<>(online.size());
        for (int i = 0; i < online.size(); i++) {
            playerStats.add(new PlayerStats(server.getUUIDOf(online.get(i)), List.of(rows[i])));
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
                sendHello(player);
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
     * Sends the hello again when a player switched to another language, so the API stats' names follow it.
     * <p>
     * The client reports its options also when another option or none changed, so only a new language counts, and only one in which some text differs. A new language spends one request of the
     * player's budget, also when nothing is sent: a hello may be half a megabyte, looking for a language means searching every pack, and a modified client could name another one in every tick.
     *
     * @param player the player whose client reported its options
     * @param nowMillis the current time in milliseconds, for the budget
     */
    public void onClientOptionsChanged(P player, long nowMillis) {
        // Without API stats the hello has no text in any language
        if (translatedStats.mods().isEmpty()) {
            return;
        }
        UUID uuid = server.getUUIDOf(player);
        HelloTexts had = helloTexts.get(uuid);
        // No entry: the player has had no hello, so there is nothing to bring up to date
        String language = server.getLanguageOf(player);
        if (had == null || had.language.equals(language)) {
            return;
        }
        // Before the texts are compared, because that may read language files
        if (!server.checkPlayerHasChannel(player, HelloPayload.TYPE) || !requestGate.tryAcquire(uuid, nowMillis)) {
            return;
        }
        // Most mods are translated into few languages, so the client often has the right texts already
        List<StatDescription> descriptions = translatedStats.descriptionsIn(language);
        if (descriptions.equals(had.descriptions)) {
            helloTexts.put(uuid, new HelloTexts(language, descriptions));
            return;
        }
        sendHello(player, language, descriptions);
    }

    /**
     * Sends a player the hello in the language their client reports.
     *
     * @param player a player whose client has the hello channel
     */
    private void sendHello(P player) {
        String language = server.getLanguageOf(player);
        sendHello(player, language, translatedStats.descriptionsIn(language));
    }

    /**
     * Sends a player the hello, and remembers the texts in it.
     *
     * @param player a player whose client has the hello channel
     * @param language the language the player's client reports
     * @param descriptions the descriptions in that language
     */
    private void sendHello(P player, String language, List<StatDescription> descriptions) {
        helloTexts.put(server.getUUIDOf(player), new HelloTexts(language, descriptions));
        server.sendTo(player, new HelloPayload(Protocol.VERSION, settings.get(ServerSettings.REFRESH_INTERVAL), translatedStats.mods(), descriptions));
    }
}
