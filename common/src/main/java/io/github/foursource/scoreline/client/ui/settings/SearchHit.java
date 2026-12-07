package io.github.foursource.scoreline.client.ui.settings;

/**
 * One setting the settings screen's search found.
 *
 * @param category the tab the setting belongs to
 * @param entry the setting
 */
public record SearchHit(SettingsCategory category, SettingEntry<?> entry) {

}
