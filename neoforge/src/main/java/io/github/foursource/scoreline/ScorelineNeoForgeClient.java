package io.github.foursource.scoreline;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.ui.tabview.StatColumn;
import io.github.foursource.scoreline.client.ui.tabview.TabListState;
import io.github.foursource.scoreline.client.ui.tabview.TabView;
import io.github.foursource.scoreline.client.ui.tabview.TabViewHook;
import io.github.foursource.scoreline.client.ui.tabview.VanillaTabListOrder;
import io.github.foursource.scoreline.client.ui.text.StatFormatters;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.platform.NeoForgeServerConnection;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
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

/**
 * NeoForge entry point for the client. NeoForge creates it on the client only, after {@link ScorelineNeoForge}, so client classes such as {@code Minecraft} are never loaded on a dedicated server.
 * <p>
 * It registers the client-bound payload handlers and forwards client events to {@link ScorelineClient}; it holds no logic of its own.
 */
@Mod(value = Constants.MOD_ID, dist = Dist.CLIENT)
public final class ScorelineNeoForgeClient {
    /** The protocol's client side; one for the whole game session, reset on each disconnect and login. */
    private final ScorelineClient client;

    /** The client's settings, loaded once at start; the TAB view reads them every frame. */
    private final ClientSettings settings;

    /**
     * Called by NeoForge when it loads the mod on the client.
     *
     * @param modBus the mod's own event bus, for setup events such as registering payload handlers
     * @param container Scoreline's mod container, for registering the config screen
     */
    public ScorelineNeoForgeClient(IEventBus modBus, ModContainer container) {
        settings = ClientSettings.load(FMLPaths.CONFIGDIR.get(), FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()), ScorelineCommon.LOG::warn);

        client = new ScorelineClient(new NeoForgeServerConnection(), StatColumn.FIXED_STAT_IDS);

        // YACL is optional: without it the Config button stays disabled. The JVM loads a class when code first uses it,
        // so behind this check no class that names YACL's types is loaded in a game without YACL.
        if (ModList.get().isLoaded(Constants.YACL_MOD_ID)) {
            NeoForgeConfigScreenRegistration.register(container, settings);
        }

        // The mixin on Hud cannot be handed objects directly, so the view goes through TabViewHook.
        // Installed at client setup: while NeoForge constructs mods, Minecraft.getInstance() is still null.
        modBus.addListener(FMLClientSetupEvent.class,
                event -> TabViewHook.install(new TabView(Minecraft.getInstance(), new TabListState(client, new StatFormatters(settings), new VanillaTabListOrder(), StatColumn.FIXED))));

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
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> client.onLogin());
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> client.onDisconnect());
    }

    /**
     * Adds the handlers for the payloads {@link ScorelineNeoForge} registered without one. They run on the client thread.
     *
     * @param event the client handler registration event on the mod bus
     */
    private void registerClientPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(HelloPayload.TYPE, (payload, context) -> client.onHello(payload));
        event.register(StatsResponsePayload.TYPE, (payload, context) -> client.onStatsResponse(payload));
    }
}
