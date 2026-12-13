package io.github.foursource.scoreline.server;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.SettingList;
import io.github.foursource.scoreline.settings.SettingStore;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;

/**
 * The server's settings layer: the values of {@code config/scoreline-server.json}, read when the server starts.
 * <p>
 * Each setting is defined once below; the definition feeds the file, the settings screen and the configuration reference. The values can be read from any thread, because the host's settings screen
 * reads them on the client thread; they are changed on the server thread only.
 */
public class ServerSettings {
    /** Collects the settings below in the order they are written. */
    private static final SettingList.Builder BUILDER = SettingList.builder();

    /** How often clients may refresh while TAB is held, in milliseconds; from one tick to a minute, on whole ticks. */
    public static final IntegerSetting REFRESH_INTERVAL = BUILDER.add(new IntegerSetting("refreshIntervalMillis", 1000, Protocol.MIN_REFRESH_MILLIS, 60000, 50, "scoreline.unit.milliseconds", "v0.4"));
    /** How many requests one player may send in a row before the refill limits them. */
    public static final IntegerSetting BUDGET_CAPACITY = BUILDER.add(new IntegerSetting("budgetCapacity", 5, 1, 20, 1, null, "v0.4"));
    /** Every server setting, in definition order; must come after the last of them. */
    public static final SettingList ALL = BUILDER.build();

    /** The file in the config folder, and in the default configs folder. */
    public static final String FILE_NAME = "scoreline-server.json";

    /** The values and the file they are saved to. */
    private final SettingStore store;

    /** What runs after a setting changed, per setting, in the order added. */
    private final Map<Setting<?>, Set<Runnable>> listeners;

    private ServerSettings(SettingStore store) {
        this.store = store;
        this.listeners = new HashMap<>();
    }

    /**
     * Reads the settings file, with the default configs file as defaults; writes the file if it is missing. Bad values and unreadable files give a warning, never an exception (see
     * {@link SettingStore}).
     *
     * @param configDir the folder that holds {@link #FILE_NAME}, normally the game's or server's {@code config/}
     * @param defaultConfigDir the default configs folder of default config files, normally {@code defaultconfigs/}
     * @param warn receives each warning, prefixed with {@code "Server: "} so the log tells it apart from the client's
     * @return the loaded settings
     */
    public static ServerSettings load(Path configDir, Path defaultConfigDir, Consumer<String> warn) {
        Consumer<String> serverWarn = message -> warn.accept("Server: " + message);
        SettingStore store = SettingStore.load(configDir.resolve(FILE_NAME), defaultConfigDir.resolve(FILE_NAME), ALL, serverWarn);

        return new ServerSettings(store);
    }

    /**
     * Changes a setting. Stores the nearest allowed value; if that differs from the current one, saves the file and then runs the setting's listeners in the order they were added. If the save fails,
     * the old value is put back and no listener runs: a change the file does not hold would be gone after a restart, so it is not applied, and the store's warning names the file. An unchanged value
     * saves nothing and runs no listener.
     *
     * @param setting one of this class's settings
     * @param value the new value; corrected to the nearest allowed one
     * @param <T> the setting's value type
     * @throws IllegalArgumentException if {@code setting} is not one of {@link #ALL}
     */
    public <T> void set(Setting<T> setting, T value) {
        boolean changed = store.apply(setting, value);
        if (changed) {
            for (Runnable listener : listeners.getOrDefault(setting, Set.of())) {
                listener.run();
            }
        }
    }

    /**
     * Changes several settings and saves the file once, all or nothing, then runs each listener of a changed setting once, also when it listens to several of them. Runs none when nothing changed or
     * the save failed; then every old value stays and the store's warning names the file.
     *
     * @param changes each setting with its new value, which must be of the setting's type
     * @throws IllegalArgumentException if a setting is not one of {@link #ALL}; then nothing is stored
     */
    public void set(Map<Setting<?>, Object> changes) {
        Set<Setting<?>> changed = store.apply(changes);
        Set<Runnable> settingsListener = new LinkedHashSet<>();
        for (Setting<?> setting : ALL.settings()) {
            if (changed.contains(setting)) {
                settingsListener.addAll(listeners.getOrDefault(setting, Set.of()));
            }
        }
        for (Runnable listener : settingsListener) {
            listener.run();
        }
    }

    /**
     * Reads a setting's current value; safe from any thread.
     *
     * @param setting one of this class's settings
     * @param <T> the setting's value type
     * @return the current value
     * @throws IllegalArgumentException if {@code setting} is not one of {@link #ALL}
     */
    public <T> T get(Setting<T> setting) {
        return store.get(setting);
    }

    /**
     * Runs {@code listener} after each change of any of the given settings.
     *
     * @param listener what to run; added once per setting, so a change of one setting runs it once
     * @param settings the settings to listen to
     */
    public void addListener(Runnable listener, List<Setting<?>> settings) {
        for (Setting<?> setting : settings) {
            addListener(listener, setting);
        }
    }

    /**
     * Runs {@code listener} after each change of the given setting, after the listeners added before it. Adding the same listener twice for one setting runs it once.
     *
     * @param listener what to run
     * @param setting the setting to listen to
     */
    public void addListener(Runnable listener, Setting<?> setting) {
        Set<Runnable> settingListeners = listeners.computeIfAbsent(setting, k -> new LinkedHashSet<>());
        settingListeners.add(listener);
    }
}
