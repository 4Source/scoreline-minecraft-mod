package io.github.foursource.scoreline.client;

import java.util.List;

import io.github.foursource.scoreline.ScorelineCommon;
import io.github.foursource.scoreline.net.RequestTimer;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.StatsRequestPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;

/**
 * The client side of the protocol: asks the server for stats while the TAB view is shown, and keeps the answers for it.
 * <p>
 * One instance lives as long as the game client and is reused across servers; {@link #onDisconnect()} and {@link #onLogin()} reset it between them. The loader module forwards its tick and network
 * events here, and the TAB view reports each frame it draws. Every method runs on the client thread, which both ticks and draws, so the state needs no synchronization.
 */
public class ScorelineClient {
    /** The settings whose columns each request asks for; read when a request is due, so a change counts from the next one. */
    private final ClientSettings settings;

    /** Decides when a request is sent; knows whether the current server has the mod. */
    private final RequestTimer requestTimer;

    /** The connection to the server. */
    private final ServerConnection connection;

    /** The latest values the server sent; read by the TAB view. */
    private final ClientStats stats;

    /** Whether the TAB view drew a frame since the last tick. The game's HUD decides when the list shows, so a drawn frame is the client's only sign that it is shown. */
    private boolean drawnSinceLastTick;

    /** Whether the TAB view was drawn during the tick before the last one; tells a frame that opens the list from one that continues it. */
    private boolean drawnDuringPreviousTick;

    /**
     * Creates the client side with no server known yet, so nothing is sent before a hello arrives.
     *
     * @param connection the client's connection to the server, as the loader sees it
     * @param settings the client's settings, already loaded
     */
    public ScorelineClient(ServerConnection connection, ClientSettings settings) {
        this.requestTimer = new RequestTimer();
        this.connection = connection;
        this.stats = new ClientStats();
        this.settings = settings;
    }

    /**
     * Handles the server's hello: from now on, requests may be sent while the TAB view is shown, and {@link #hasServerHello()} tells the view it may show stat columns.
     *
     * @param hello the hello the server sent at login
     */
    public void onHello(HelloPayload hello) {
        ScorelineCommon.PAYLOAD_LOG.debug("Client received: hello version={} refresh={}ms mods={} descriptions={}", hello.protocolVersion(), hello.refreshMillis(), hello.mods(), hello.descriptions());
        requestTimer.onHello(hello.protocolVersion(), hello.refreshMillis());
    }

    /**
     * Forgets the server, its values and whether the view was shown, so the next server starts without a hello and with an empty list. Safe to call after leaving a server without the mod.
     */
    public void onDisconnect() {
        reset();
    }

    /**
     * Forgets the previous server as {@link #onDisconnect()} does. A proxy that moves the player to another server logs the client in again without disconnecting it, so without this the old server's
     * hello and values would stay. The new server's hello always arrives after its login, so it is never forgotten here.
     */
    public void onLogin() {
        reset();
    }

    /**
     * Sends a request for the stats passed to the constructor when the TAB view is shown and the timer says one is due. Called every client tick, also in the main menu.
     * <p>
     * "Shown" means the view drew a frame since the last tick. The flags are moved on before anything else, also without a connection, so a frame drawn on one server cannot count on the next.
     *
     * @param nowMillis the current time in milliseconds; passed in so the time source stays with the caller
     */
    public void onTick(long nowMillis) {
        // Move the frame flags on to this tick first, whatever happens below
        boolean shown = drawnSinceLastTick;
        drawnDuringPreviousTick = shown;
        drawnSinceLastTick = false;

        // No connection, or a server without the mod: there is nobody to ask
        if (!connection.checkServerHasChannel(StatsRequestPayload.TYPE)) {
            return;
        }

        // The timer treats "shown" as it treated "TAB held" before: a new showing asks at once, a continued one once per interval
        if (requestTimer.shouldSend(shown, nowMillis)) {
            List<String> requestIds = settings.statColumnIds();
            if (!requestIds.isEmpty()) {
                // The client startup check searches the log for this line: on a server without Scoreline it must never appear
                ScorelineCommon.PAYLOAD_LOG.debug("Client sent: stats_request statIds={}", requestIds);
                connection.sendToServer(new StatsRequestPayload(requestIds));
            }
        }
    }

    /**
     * Handles the server's stats_response: keeps its values for the TAB view and writes one DEBUG line.
     * <p>
     * A response without a hello is dropped: it is a late answer from the server the client just left, and its values must not appear on the next one.
     *
     * @param response the server's answer: one row per online player, with one value per stat ID
     */
    public void onStatsResponse(StatsResponsePayload response) {
        ScorelineCommon.PAYLOAD_LOG.debug("Client received: stats_response statIds={} players={}", response.statIds(), response.players().size());
        // Logged before the check, so a dropped late answer still shows up in the log
        if (!requestTimer.hasHello()) {
            return;
        }

        stats.onResponse(response);
    }

    /**
     * Whether the current server sent a valid hello, so it has Scoreline and can fill stat columns: the TAB view shows them only then.
     *
     * @return {@code true} between a valid hello and the next disconnect
     */
    public boolean hasServerHello() {
        return requestTimer.hasHello();
    }

    /**
     * Records that the TAB view drew a frame, so the next tick knows the list is shown. Called by the view on every frame it draws, which is more often than the client ticks.
     *
     * @return {@code true} if this frame opens the list: nothing was drawn during the previous tick or since the last one. The view then starts its hearts afresh, as vanilla does when its list opens
     */
    public boolean onTabViewDrawn() {
        // Decided before the flag is set, or every frame would look like a continued showing
        boolean result = !isTabViewShown();
        drawnSinceLastTick = true;

        return result;
    }

    /**
     * Whether the TAB view is shown: it drew a frame since the last tick or during the previous one. Looking back one tick keeps it shown right after a tick, before the next frame is drawn; after the
     * list closes, it counts as shown until a whole tick passed without a frame.
     *
     * @return {@code true} while the list is shown, so the mouse wheel belongs to it
     */
    public boolean isTabViewShown() {
        return drawnSinceLastTick || drawnDuringPreviousTick;
    }

    /**
     * The latest values the server sent, for the TAB view.
     *
     * @return the table; always the same instance, cleared on disconnect
     */
    public ClientStats getStats() {
        return stats;
    }

    /** Forgets the hello, the values and whether the view was shown. */
    private void reset() {
        requestTimer.onDisconnect();
        stats.clear();
        drawnSinceLastTick = false;
        drawnDuringPreviousTick = false;
    }
}
