package io.github.foursource.scoreline.client.ui.settings;

import java.util.Map;

import io.github.foursource.scoreline.settings.Setting;

/**
 * The server this game runs itself: the integrated server in singleplayer or on a LAN host. Its settings appear in the settings screen's Server tab.
 * <p>
 * The screen runs on the client thread, while the server's settings may only change on the server thread. So this offers a setting's value and a change of it, never the server's settings themselves,
 * and the change runs on the server thread.
 */
public interface HostedServer {
    /**
     * A server setting's current value; safe from any thread.
     *
     * @param setting one of the server's settings
     * @param <T> the setting's value type
     * @return the current value
     */
    <T> T get(Setting<T> setting);

    /**
     * Changes several server settings on the server thread and saves the server's file once; waits for it.
     *
     * @param changes each setting with its new value, which must be of the setting's type
     */
    void set(Map<Setting<?>, Object> changes);
}
