package io.github.foursource.scoreline.client.ui.settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

/**
 * A hosted server for tests: reads and changes a {@link ServerSettings} at once, on the calling thread, and records the changes of every {@link #set} call.
 */
public class FakeHostedServer implements HostedServer {
    /** The server's settings, as the screen reads and changes them. */
    private final ServerSettings settings;

    /** The changes of every {@link #set} call, in order. */
    final List<Map<Setting<?>, Object>> changed = new ArrayList<>();

    /**
     * Creates a hosted server over the given settings.
     *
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
    public void set(Map<Setting<?>, Object> changes) {
        changed.add(Map.copyOf(changes));
        settings.set(changes);
    }

}
