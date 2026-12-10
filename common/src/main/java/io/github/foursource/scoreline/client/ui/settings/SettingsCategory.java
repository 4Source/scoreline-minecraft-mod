package io.github.foursource.scoreline.client.ui.settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

/**
 * One tab of the settings screen.
 *
 * @param nameKey the translation key of the tab's name
 * @param docsPage the docs page that describes the tab's settings, relative to a docs version's folder, such as {@code players/configuration}
 * @param entries the tab's settings, in the order they are shown
 * @param save saves the pending changes of the tab's file at once; tabs of one file share the same instance
 */
public record SettingsCategory(String nameKey, String docsPage, List<SettingEntry<?>> entries, Consumer<Map<Setting<?>, Object>> save) {

    /**
     * The settings screen's tabs: General, then Server when this game runs a server.
     *
     * @param client the client's settings
     * @param hosted the server this game runs, if any
     * @return the tabs, in the order they are shown
     */
    public static List<SettingsCategory> all(ClientSettings client, Optional<HostedServer> hosted) {
        List<SettingsCategory> categories = new ArrayList<>();

        Consumer<Map<Setting<?>, Object>> saveClient = client::set;
        List<SettingEntry<?>> clientEntries = ClientSettings.ALL.settings().stream().filter(s -> s != ClientSettings.STAT_COLUMNS).<SettingEntry<?>>map(setting -> clientEntry(client, setting))
                .toList();
        categories.add(new SettingsCategory("scoreline.settings.category.general", "players/configuration", clientEntries, saveClient));
        hosted.ifPresent(server -> {
            List<SettingEntry<?>> serverEntries = ServerSettings.ALL.settings().stream().<SettingEntry<?>>map(setting -> serverEntry(server, setting)).toList();
            categories.add(new SettingsCategory("scoreline.settings.category.server", "admins/configuration", serverEntries, server::set));
        });

        return List.copyOf(categories);
    }

    /**
     * A client setting: read on the client thread, saved with the tab's other changes.
     *
     * @param client the client's settings
     * @param setting one of the client's settings
     * @param <T> the setting's value type
     * @return the entry
     */
    private static <T> SettingEntry<T> clientEntry(ClientSettings client, Setting<T> setting) {
        return new SettingEntry<>(setting, () -> client.get(setting));
    }

    /**
     * A setting of the hosted server: read from the client thread, which is safe, and saved through the tab's {@code save}, which runs on the server thread.
     *
     * @param hosted the server this game runs
     * @param setting one of the server's settings
     * @param <T> the setting's value type
     * @return the entry
     */
    private static <T> SettingEntry<T> serverEntry(HostedServer hosted, Setting<T> setting) {
        return new SettingEntry<>(setting, () -> hosted.get(setting));
    }
}
