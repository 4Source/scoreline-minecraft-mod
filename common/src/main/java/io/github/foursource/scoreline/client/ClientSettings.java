package io.github.foursource.scoreline.client;

import java.nio.file.Path;
import java.util.function.Consumer;

import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.SettingList;
import io.github.foursource.scoreline.settings.SettingStore;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;

/**
 * The client's settings layer: the settings of {@code config/scoreline-client.json}, each defined once here, so the file, the settings screen and the configuration reference list the same ones.
 * <p>
 * Used on the client thread only. There are no change listeners: the TAB view reads the settings on every frame.
 */
public class ClientSettings {
    /** Collects the settings below in the order they are written. */
    private static final SettingList.Builder BUILDER = SettingList.builder();

    /** How time stats are written; labeled whole units by default. */
    public static final EnumSetting<TimeFormat> TIME_FORMAT = BUILDER.add(new EnumSetting<>("timeFormat", TimeFormat.class, TimeFormat.LABELED, "v0.4"));
    /** Every client setting, in definition order; must come after the last of them. */
    public static final SettingList ALL = BUILDER.build();

    /** The file in the config folder, and in the default configs folder. */
    public static final String FILE_NAME = "scoreline-client.json";

    /** The values and the file they are saved to. */
    private final SettingStore store;

    /** Use {@link #load}. */
    private ClientSettings(SettingStore store) {
        this.store = store;
    }

    /**
     * Reads the settings file, with the default configs file as defaults; writes the file if it is missing. Bad values and unreadable files give a warning, never an exception (see
     * {@link SettingStore}).
     *
     * @param configDir the folder that holds {@link #FILE_NAME}, normally the game's {@code config/}
     * @param defaultConfigDir the default configs folder of default config files, normally {@code defaultconfigs/}
     * @param warn receives each warning, prefixed with {@code "Client: "} so the log tells it apart from the server's
     * @return the loaded settings
     */
    public static ClientSettings load(Path configDir, Path defaultConfigDir, Consumer<String> warn) {
        Consumer<String> clientWarn = message -> warn.accept("Client: " + message);
        SettingStore store = SettingStore.load(configDir.resolve(FILE_NAME), defaultConfigDir.resolve(FILE_NAME), ALL, clientWarn);

        return new ClientSettings(store);
    }

    /**
     * Changes a setting and saves it at once. Stores the nearest allowed value; if that differs from the current one, saves the file. If the save fails, the old value is put back: a change the file
     * does not hold would be gone after a restart, so it is not applied, and the store's warning names the file. An unchanged value saves nothing.
     *
     * @param setting one of this class's settings
     * @param value the new value; corrected to the nearest allowed one
     * @param <T> the setting's value type
     * @throws IllegalArgumentException if {@code setting} is not one of {@link #ALL}
     */
    public <T> void set(Setting<T> setting, T value) {
        T previous = store.get(setting);
        if (store.set(setting, value)) {
            if (!store.save()) {
                // Not written, so not applied: the screen shows the old value again
                store.set(setting, previous);
            }
        }
    }

    /**
     * Reads a setting's current value.
     *
     * @param setting one of this class's settings
     * @param <T> the setting's value type
     * @return the current value
     * @throws IllegalArgumentException if {@code setting} is not one of {@link #ALL}
     */
    public <T> T get(Setting<T> setting) {
        return store.get(setting);
    }
}
