package io.github.foursource.scoreline.client.ui.settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

/**
 * What the settings screen holds: its tabs, their settings and how each setting reads and changes its value. The screen itself only draws this.
 * <p>
 * Built anew each time the screen opens, so the Server tab follows whether a server runs in this game at that moment.
 */
public final class SettingsScreenContent {
    /** The tabs, in the order they are shown. */
    private final List<SettingsCategory> categories;

    /**
     * Creates the content from its tabs; public so the client check can show a list of made-up settings longer than the screen.
     *
     * @param categories the tabs, in the order they are shown
     */
    public SettingsScreenContent(List<SettingsCategory> categories) {
        this.categories = categories;
    }

    /**
     * The content for the current game: the General tab, and the Server tab when this game runs its own server.
     *
     * @param client the client's settings
     * @param hosted the server this game runs itself; empty in the main menu and on someone else's server, LAN guests included
     * @return the screen's content
     */
    public static SettingsScreenContent of(ClientSettings client, Optional<HostedServer> hosted) {
        List<SettingsCategory> categories = new ArrayList<>();
        categories.add(new SettingsCategory("scoreline.settings.category.general", "players/configuration", List.of(clientEntry(client, ClientSettings.TIME_FORMAT))));
        hosted.ifPresent(server -> {
            List<SettingEntry<?>> serverEntries = ServerSettings.ALL.settings().stream().<SettingEntry<?>>map(setting -> serverEntry(server, setting)).toList();
            categories.add(new SettingsCategory("scoreline.settings.category.server", "admins/configuration", serverEntries));
        });

        return new SettingsScreenContent(List.copyOf(categories));
    }

    /**
     * The screen's tabs.
     *
     * @return the tabs in the order they are shown: General, then Server when present
     */
    public List<SettingsCategory> categories() {
        return categories;
    }

    /**
     * A client setting: read and changed on the client thread, saved at once.
     *
     * @param client the client's settings
     * @param setting one of the client's settings
     * @param <T> the setting's value type
     * @return the entry
     */
    private static <T> SettingEntry<T> clientEntry(ClientSettings client, Setting<T> setting) {
        return new SettingEntry<>(setting, () -> client.get(setting), value -> client.set(setting, value));
    }

    /**
     * A setting of the hosted server: read from the client thread, which is safe, and changed through {@link HostedServer#set}, which runs the change on the server thread.
     *
     * @param hosted the server this game runs
     * @param setting one of the server's settings
     * @param <T> the setting's value type
     * @return the entry
     */
    private static <T> SettingEntry<T> serverEntry(HostedServer hosted, Setting<T> setting) {
        return new SettingEntry<>(setting, () -> hosted.get(setting), value -> hosted.set(setting, value));
    }
}
