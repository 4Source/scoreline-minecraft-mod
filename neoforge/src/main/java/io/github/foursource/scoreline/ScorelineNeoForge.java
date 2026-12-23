package io.github.foursource.scoreline;

import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatProvider;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.StatsRequestPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.platform.NeoForgeGameServer;
import io.github.foursource.scoreline.platform.Services;
import io.github.foursource.scoreline.server.GameServer;
import io.github.foursource.scoreline.server.TranslatedStats;
import io.github.foursource.scoreline.server.PackLanguageFiles;
import io.github.foursource.scoreline.server.ScorelineServer;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.server.ServerStats;
import io.github.foursource.scoreline.server.StatProviders;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ClientInformationUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * NeoForge entry point for both sides. NeoForge creates this class once when it loads the mod, on the client and on a dedicated server.
 * <p>
 * It registers the payloads and forwards server events to {@link ScorelineServer}; it holds no logic of its own. The client events go through {@link ScorelineNeoForgeClient}, which NeoForge creates
 * on the client only.
 */
@Mod(Constants.MOD_ID)
public final class ScorelineNeoForge {
    /**
     * The version NeoForge compares when a modded client joins a modded server: if both have the channel and the versions differ, it refuses the login and names Scoreline, even though the channel is
     * optional.
     * <p>
     * Raised only for a change that breaks compatibility, such as a payload whose format changes or loses a field, and only in a new major version of Scoreline. Compatible changes, such as a field
     * appended to the hello, raise {@link io.github.foursource.scoreline.net.Protocol#VERSION} instead, which the hello carries (spec: Mixed mod versions).
     */
    private static final String CHANNEL_VERSION = "1";

    /**
     * The protocol's server side for the running server; {@code null} while no server runs. In singleplayer every world opened starts a new integrated server, so this is replaced each time.
     */
    private ScorelineServer<ServerPlayer> server;

    /**
     * The running server's settings; {@code null} while no server runs. Static, because the client's settings screen reaches it from the other {@code @Mod} class; volatile, because the screen reads
     * it on the client thread while the server thread sets it.
     */
    private static volatile ServerSettings settings;

    /**
     * Called by NeoForge when it loads the mod.
     *
     * @param modBus the mod's own event bus, for setup events such as registering payloads
     * @param modContainer the mod's container, which holds its metadata
     */
    public ScorelineNeoForge(IEventBus modBus, ModContainer modContainer) {
        // The version comes from neoforge.mods.toml, which the build fills from gradle.properties.
        ScorelineCommon.init(modContainer.getModInfo().getVersion().toString());

        modBus.addListener(this::registerPayloads);

        NeoForge.EVENT_BUS.addListener(this::onServerStarting);
        NeoForge.EVENT_BUS.addListener(this::onServerStopped);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(this::onClientInformationUpdated);
    }

    /**
     * The settings of the server that runs in this process: the integrated server in singleplayer or on a LAN host, or the dedicated server.
     *
     * @return the settings, or empty while no server runs, as on a client connected to someone else's server
     */
    public static Optional<ServerSettings> runningServerSettings() {
        return Optional.ofNullable(settings);
    }

    /**
     * Registers the three payloads on both sides. They are optional, so a vanilla client can join this server and a modded client can join a vanilla server.
     * <p>
     * The client-bound payloads are registered without a handler here: their handlers are client code and are added in {@link ScorelineNeoForgeClient}. Handlers run on the main thread, NeoForge's
     * default.
     *
     * @param event the registration event on the mod bus
     */
    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        // optional() returns a copy; only payloads registered through that copy are optional
        PayloadRegistrar registrar = event.registrar(CHANNEL_VERSION).optional();
        registrar.playToServer(StatsRequestPayload.TYPE, StatsRequestPayload.STREAM_CODEC, this::onStatsRequest);
        registrar.playToClient(HelloPayload.TYPE, HelloPayload.STREAM_CODEC);
        registrar.playToClient(StatsResponsePayload.TYPE, StatsResponsePayload.STREAM_CODEC);
    }

    /**
     * Answers a stats request and sends the response back to the requester, if there is one.
     *
     * @param payload the request
     * @param context the connection the request came from
     */
    private void onStatsRequest(StatsRequestPayload payload, IPayloadContext context) {
        if (server != null && context.player() instanceof ServerPlayer player) {
            server.onStatsRequest(player, payload.statIds(), Util.getMillis()).ifPresent(context::reply);
        }
    }

    /**
     * Collects the stats other mods define and describes them for the hello, loads the server settings and creates the protocol's server side before any player can join; a change of the settings
     * reaches the server side through a listener.
     *
     * @param event the server start event
     */
    private void onServerStarting(ServerStartingEvent event) {
        GameServer<ServerPlayer> gameServer = new NeoForgeGameServer(event.getServer());
        // A new loader for each start: a loader keeps the providers it created, and a new singleplayer world must not get those of the last one
        List<StatDefinition> definitions = StatProviders.definitionsOf(ServiceLoader.load(StatProvider.class, StatProvider.class.getClassLoader()).iterator(), ScorelineCommon.LOG::warn);
        ServerStats<ServerPlayer> serverStats = new ServerStats<>(gameServer, definitions, ScorelineCommon.LOG::warn, System::nanoTime);
        ServerSettings settings = ServerSettings.load(FMLPaths.CONFIGDIR.get(), FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()), ScorelineCommon.LOG::warn);
        // The resource manager is asked on every read, because /reload replaces it
        PackLanguageFiles files = new PackLanguageFiles(() -> event.getServer().getServerResources().resourceManager(), ScorelineCommon.LOG::warn);
        TranslatedStats translatedStats = new TranslatedStats(serverStats.definitions(), files, Services.PLATFORM::modNameOf, ScorelineCommon.LOG::warn);
        server = new ScorelineServer<>(gameServer, settings, serverStats, translatedStats);
        settings.addListener(server::onRefreshIntervalChanged, ServerSettings.REFRESH_INTERVAL);
        settings.addListener(server::onBudgetCapacityChanged, ServerSettings.BUDGET_CAPACITY);
        ScorelineNeoForge.settings = settings;
    }

    /**
     * Drops the protocol's server side and its settings, so the next server starts fresh and the screen no longer offers them.
     *
     * @param event the server stop event
     */
    private void onServerStopped(ServerStoppedEvent event) {
        server = null;
        settings = null;
    }

    /**
     * Forwards a login to the server side, which sends the hello.
     *
     * @param event the login event; its player is a {@link ServerPlayer} on the server
     */
    private void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (server != null && event.getEntity() instanceof ServerPlayer player) {
            server.onJoin(player);
        }
    }

    /**
     * Forwards a logout to the server side, which forgets the player.
     *
     * @param event the logout event; its player is a {@link ServerPlayer} on the server
     */
    private void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (server != null && event.getEntity() instanceof ServerPlayer player) {
            server.onLeave(player);
        }
    }

    /**
     * Forwards a client's options to the server side, which sends the hello again when the language changed.
     *
     * @param event the event NeoForge posts after storing the options; it comes for every option, also for unchanged ones
     */
    private void onClientInformationUpdated(ClientInformationUpdatedEvent event) {
        if (server != null) {
            server.onClientOptionsChanged(event.getEntity(), Util.getMillis());
        }
    }
}
