package io.github.foursource.scoreline.client.ui.settings;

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
     * Changes a server setting on the server thread and returns once the change has run, so it has taken effect when this returns. Gives up with a warning when the server does not get to it in time,
     * such as a server that is stopping. Never throws.
     *
     * @param setting one of the server's settings
     * @param value the new value; corrected to the nearest allowed one
     * @param <T> the setting's value type
     */
    <T> void set(Setting<T> setting, T value);
}
