package io.github.foursource.scoreline.client.ui.settings;

import java.util.function.Supplier;

import io.github.foursource.scoreline.settings.Setting;

/**
 * One setting in the settings screen, with the two functions that bind it to its values.
 *
 * @param setting the setting's definition, for its name, description, allowed values and default
 * @param current reads the current value each time it is called, so a change made outside the screen shows
 * @param <T> the setting's value type
 */
public record SettingEntry<T>(Setting<T> setting, Supplier<T> current) {

}
