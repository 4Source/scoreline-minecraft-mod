package io.github.foursource.scoreline.client.ui.settings;

import java.util.List;

/**
 * One tab of the settings screen.
 *
 * @param nameKey the translation key of the tab's name
 * @param entries the tab's settings, in the order they are shown
 */
public record SettingsCategory(String nameKey, List<SettingEntry<?>> entries) {

}
