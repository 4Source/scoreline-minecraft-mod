package io.github.foursource.scoreline;

import java.util.Optional;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ui.settings.HostedServer;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreenContent;
import io.github.foursource.scoreline.client.ui.settings.WaitingHostedServer;
import io.github.foursource.scoreline.client.ui.settings.YaclSettingsScreenFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Connects the mod list's Config button to the settings screen.
 * <p>
 * Called only when YACL is installed. A class of its own, so {@link ScorelineNeoForgeClient} names nothing that leads to YACL's types outside that check.
 */
public final class NeoForgeConfigScreenRegistration {
    /** How long the screen waits for the server thread to apply a change. */
    private static final long SERVER_TASK_TIMEOUT_MILLIS = 5000;

    private NeoForgeConfigScreenRegistration() {}

    /**
     * Registers the settings screen as the mod's config screen. The mod list enables its Config button for mods that registered one.
     *
     * @param container Scoreline's mod container
     * @param settings the client's settings
     */
    public static void register(ModContainer container, ClientSettings settings) {
        // Built on each open, so the Server tab follows whether a world runs in this game at that moment
        container.registerExtensionPoint(IConfigScreenFactory.class, (modContainer, parent) -> YaclSettingsScreenFactory.create(SettingsScreenContent.of(settings, hostedServer()), parent));
    }

    /**
     * The server this game runs itself.
     *
     * @return the integrated server in singleplayer or on a LAN host; empty in the main menu and on someone else's server, where there is no singleplayer server, and while that server is starting or
     * has stopped
     */
    private static Optional<HostedServer> hostedServer() {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) {
            return Optional.empty();
        }
        return ScorelineNeoForge.runningServerSettings().map(s -> new WaitingHostedServer(s, server::submit, SERVER_TASK_TIMEOUT_MILLIS, ScorelineCommon.LOG::warn, ScorelineCommon.LOG::error));
    }
}
