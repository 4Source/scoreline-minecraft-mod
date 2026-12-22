package io.github.foursource.scoreline;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.ui.tabview.TabListOrder;
import io.github.foursource.scoreline.client.ui.tabview.TabListState;
import io.github.foursource.scoreline.client.ui.tabview.TabView;
import io.github.foursource.scoreline.client.ui.tabview.TabViewHook;
import io.github.foursource.scoreline.client.ui.text.StatCatalog;
import io.github.foursource.scoreline.client.ui.text.StatFormatters;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.platform.NeoForgeServerConnection;
import io.github.foursource.scoreline.platform.Services;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * NeoForge entry point for the client. NeoForge creates it on the client only, after {@link ScorelineNeoForge}, so client classes such as {@code Minecraft} are never loaded on a dedicated server.
 * <p>
 * It registers the client-bound payload handlers and forwards client events to {@link ScorelineClient}, and the hello, login, disconnect and tag events to the {@link StatCatalog}; it holds no logic
 * of its own.
 */
@Mod(value = Constants.MOD_ID, dist = Dist.CLIENT)
public final class ScorelineNeoForgeClient {
    /** The protocol's client side; one for the whole game session, reset on each disconnect and login. */
    private final ScorelineClient client;

    /** The client's settings, loaded once at start; the TAB view reads them every frame. */
    private final ClientSettings settings;

    /** Names every stat the client shows; one for the whole game session, so an unknown stat is warned about once. */
    private final StatCatalog statCatalog;

    /**
     * Called by NeoForge when it loads the mod on the client.
     *
     * @param modBus the mod's own event bus, for setup events such as registering payload handlers
     * @param container Scoreline's mod container, for registering the config screen
     */
    public ScorelineNeoForgeClient(IEventBus modBus, ModContainer container) {
        settings = ClientSettings.load(FMLPaths.CONFIGDIR.get(), FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()), ScorelineCommon.LOG::warn);

        client = new ScorelineClient(new NeoForgeServerConnection(), settings);

        statCatalog = new StatCatalog(ScorelineCommon.LOG::warn, () -> TabViewHook.installed().ifPresent(TabView::onStatsChanged), Services.PLATFORM::modNameOf);

        NeoForgeConfigScreenRegistration.register(container, settings, statCatalog);

        // The mixin on Hud cannot be handed objects directly, so the view goes through TabViewHook.
        // Installed at client setup: while NeoForge constructs mods, Minecraft.getInstance() is still null.
        modBus.addListener(FMLClientSetupEvent.class, event -> TabViewHook.install(
                new TabView(Minecraft.getInstance(), new TabListState(client, settings, statCatalog::lookUp, new StatFormatters(settings, ScorelineNeoForgeClient::rawText), TabListOrder.VANILLA))));

        // A resource reload can change the font or the language, so the view measures its texts again on the next frame
        modBus.addListener(AddClientReloadListenersEvent.class, event -> {
            Identifier id = Identifier.fromNamespaceAndPath(Constants.MOD_ID, "tab_view");
            event.addListener(id, (ResourceManagerReloadListener) manager -> TabViewHook.installed().ifPresent(TabView::onResourcesReloaded));
            // After the fonts, so a frame drawn during the reload cannot measure with the old font and clear the flag
            event.addDependency(VanillaClientListeners.FONTS, id);
        });

        modBus.addListener(this::registerClientPayloadHandlers);

        // The event class is given explicitly, so the subscription does not depend on reading the type from the lambda
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> client.onTick(Util.getMillis()));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, this::onLogin);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, this::onDisconnect);
        NeoForge.EVENT_BUS.addListener(TagsUpdatedEvent.ClientPacketReceived.class, event -> statCatalog.onTagsUpdated());
    }

    /**
     * Adds the handlers for the payloads {@link ScorelineNeoForge} registered without one. They run on the client thread.
     *
     * @param event the client handler registration event on the mod bus
     */
    private void registerClientPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(HelloPayload.TYPE, this::onHello);
        event.register(StatsResponsePayload.TYPE, (payload, context) -> client.onStatsResponse(payload));
    }

    /**
     * Gives a text as the language file has it, with its {@code %s} still in place.
     *
     * @param text the key, and the fallback for a client without a translation
     * @return the client's own translation, else the fallback, else the key
     */
    private static String rawText(StatText text) {
        Language language = Language.getInstance();
        return text.fallback() == null ? language.getOrDefault(text.key()) : language.getOrDefault(text.key(), text.fallback());
    }

    /**
     * Passes a server's hello to the client side of the protocol and to the stat catalog.
     *
     * @param payload the hello
     * @param context the network context, not needed
     */
    private void onHello(HelloPayload payload, IPayloadContext context) {
        client.onHello(payload);
        statCatalog.onHello(payload);
    }

    /**
     * Starts a new connection without the last server's stats: a server without Scoreline sends no hello that would replace them.
     *
     * @param event the login event, not needed
     */
    private void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        client.onLogin();
        statCatalog.onServerLeft();
    }

    /**
     * Drops the server's stats when the player leaves it.
     *
     * @param event the logout event, not needed
     */
    private void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        client.onDisconnect();
        statCatalog.onServerLeft();
    }
}
