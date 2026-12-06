package io.github.foursource.scoreline.settings;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The settings of one config file, in definition order. The order is the order of the file, the settings screen and the configuration reference.
 * <p>
 * A settings class defines each setting once, in the line that also adds it to the list:
 *
 * <pre>{@code
 * private static final SettingList.Builder DEFINE = SettingList.builder();
 * static final IntegerSetting REFRESH_INTERVAL = DEFINE.add(new IntegerSetting(...));
 * static final SettingList ALL = DEFINE.build();
 * }</pre>
 *
 * Static fields are initialized in the order they are written, so {@code ALL} must come after the last setting. A setting written below it makes {@link Builder#add} throw, so the class fails to
 * initialize instead of leaving the setting out.
 */
public final class SettingList {
    /** Unmodifiable, so neither the store nor the screen can change the list the other sees. */
    private final List<Setting<?>> settings;

    /**
     * Wraps the builder's result; only {@link Builder#build} makes lists.
     *
     * @param settings the settings in definition order; unmodifiable
     */
    private SettingList(List<Setting<?>> settings) {
        this.settings = settings;
    }

    /**
     * Starts a list.
     *
     * @return a new, empty builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * The settings of the file.
     *
     * @return the settings in definition order; unmodifiable
     */
    public List<Setting<?>> settings() {
        return settings;
    }

    /** Collects the settings of one list. Builds exactly one list; not thread-safe, which static initialization does not need. */
    public static final class Builder {
        /** By key, to find a duplicate; linked, so the values keep the order they were added in. */
        private final Map<String, Setting<?>> settings;
        /** Whether {@link #build} was called, after which the builder takes nothing more. */
        private boolean isBuilt;

        /** Creates an empty builder; use {@link SettingList#builder()}. */
        private Builder() {
            settings = new LinkedHashMap<>();
        }

        /**
         * Appends a setting.
         *
         * @param setting the setting to append
         * @param <S> the setting's own type
         * @return {@code setting}, so the constant that holds it keeps its own type
         * @throws IllegalArgumentException if a setting with the same key was added
         * @throws IllegalStateException if the list was already built
         */
        public <S extends Setting<?>> S add(S setting) {
            if (isBuilt) {
                throw new IllegalStateException("This builder has already built its SettingList and takes no more settings");
            }
            if (settings.containsKey(setting.key())) {
                throw new IllegalArgumentException("Duplicate setting key: " + setting.key());
            }
            settings.put(setting.key(), setting);
            return setting;
        }

        /**
         * Ends the list; afterwards the builder takes no more.
         *
         * @return the list of the settings added, in the order added
         * @throws IllegalStateException if the list was already built
         */
        public SettingList build() {
            if (isBuilt) {
                throw new IllegalStateException("This builder has already built its SettingList");
            }
            isBuilt = true;
            // A copy, so the list cannot change through the builder, and unmodifiable through its getter
            return new SettingList(List.copyOf(settings.values()));
        }
    }
}
