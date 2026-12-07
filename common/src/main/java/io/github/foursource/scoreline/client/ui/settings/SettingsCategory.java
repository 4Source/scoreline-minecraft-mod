package io.github.foursource.scoreline.client.ui.settings;

import java.util.List;

/**
 * One tab of the settings screen.
 *
 * @param nameKey the translation key of the tab's name
 * @param docsPage the docs page that describes the tab's settings, relative to a docs version's folder, such as {@code players/configuration}
 * @param entries the tab's settings, in the order they are shown
 */
public record SettingsCategory(String nameKey, String docsPage, List<SettingEntry<?>> entries) {

}
