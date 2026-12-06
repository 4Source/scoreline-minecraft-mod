package io.github.foursource.scoreline.client.ui.settings;

import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import net.minecraft.network.chat.Component;

/**
 * How the settings screen shows a setting's value, apart from the code that draws the screen.
 */
public final class SettingValueTexts {
    /** A choice's name with its example, {@code %s (%s)} in English, so a language can place the example its own way. */
    public static final String CHOICE_WITH_EXAMPLE_KEY = "scoreline.settings.choiceWithExample";

    /** The duration each time format shows as its example: one hour and thirty minutes, in ticks. */
    static final long TIME_EXAMPLE_TICKS = 5_400L * 20;

    private SettingValueTexts() {}

    /**
     * The text of a whole-number value, as a slider shows it.
     *
     * @param setting the setting, for its unit
     * @param value the value to show
     * @return the value with its unit, for example {@code 1000 ms}, or the bare number for a setting without a unit, such as a count
     */
    public static Component of(IntegerSetting setting, int value) {
        if (setting.unitKey() == null) {
            return Component.literal(String.valueOf(value));
        }
        else {
            return Component.translatable(setting.unitKey(), value);
        }
    }

    /**
     * The text of one choice of an enum setting.
     *
     * @param setting the setting, for the choice's translation key
     * @param value the choice to show
     * @param <E> the enum
     * @return the choice's translated name; for a time format followed by the example it writes, so the example always matches what the player list shows
     */
    public static <E extends Enum<E>> Component of(EnumSetting<E> setting, E value) {
        Component name = Component.translatable(setting.valueKey(value));
        if (value instanceof TimeFormat format) {
            return Component.translatable(CHOICE_WITH_EXAMPLE_KEY, name, format.format(TIME_EXAMPLE_TICKS));
        }
        return name;
    }
}
