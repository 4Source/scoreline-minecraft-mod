package io.github.foursource.scoreline.client.ui.settings;

import java.util.ArrayList;
import java.util.List;

import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

/**
 * A hosted server for tests: reads and changes a {@link ServerSettings} at once, on the calling thread, and records which setting each {@link #set} changed.
 */
public class FakeHostedServer implements HostedServer {
    /** The server's settings, as the screen reads and changes them. */
    private final ServerSettings settings;

    /** The setting of every {@link #set} call, in order. */
    final List<Setting<?>> changed = new ArrayList<>();

    /**
     * @param settings the server's settings
     */
    FakeHostedServer(ServerSettings settings) {
        this.settings = settings;
    }

    @Override
    public <T> T get(Setting<T> setting) {
        return settings.get(setting);
    }

    @Override
    public <T> void set(Setting<T> setting, T value) {
        changed.add(setting);
        settings.set(setting, value);
    }
}
