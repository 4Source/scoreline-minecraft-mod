package io.github.foursource.scoreline;

import java.util.Optional;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ui.settings.DocsLinks;
import io.github.foursource.scoreline.client.ui.settings.HostedServer;
import io.github.foursource.scoreline.client.ui.settings.SettingsCategory;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreen;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreenState;
import io.github.foursource.scoreline.client.ui.settings.WaitingHostedServer;
import io.github.foursource.scoreline.client.ui.text.StatCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.server.IntegratedServer;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Connects the mod list's Config button to the settings screen.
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
     * @param catalog names the stats of the stat columns and lists them for the picker
     */
    public static void register(ModContainer container, ClientSettings settings, StatCatalog catalog) {
        // Built on each open, so the Server tab follows whether a world runs in this game at that moment
        container.registerExtensionPoint(IConfigScreenFactory.class, (modContainer, parent) -> new SettingsScreen(parent,
                new SettingsScreenState(SettingsCategory.all(settings, hostedServer()), I18n::get), DocsLinks.versionBase(modContainer.getModInfo().getVersion().toString()), catalog));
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
