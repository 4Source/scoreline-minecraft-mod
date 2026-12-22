package io.github.foursource.scoreline.client.ui.settings;

import java.util.Optional;
import java.util.function.Function;

import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import net.minecraft.network.chat.Component;

/**
 * How the settings screen shows a setting's value, apart from the code that draws the screen.
 */
public final class SettingValueTexts {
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
     * @return the choice's translated name; an example, where the choice has one, is {@link #exampleOf}'s
     */
    public static <E extends Enum<E>> Component of(EnumSetting<E> setting, E value) {
        return Component.translatable(setting.valueKey(value));
    }

    /**
     * The example of what a value does, which the description panel shows below the description.
     *
     * @param value a setting's value
     * @return for a time format, what it writes for one hour and thirty minutes, so the example always matches what the player list shows; empty for every other value
     */
    public static Optional<String> exampleOf(Object value) {
        if (value instanceof TimeFormat format) {
            return Optional.of(format.format(TIME_EXAMPLE_TICKS));
        }
        return Optional.empty();
    }

    /**
     * The text of a stat, as a column's button shows it.
     *
     * @param statId the stat's ID, or {@code ""} for a column without a stat
     * @param lookUp finds a stat's column; empty for a stat neither the game nor the server has
     * @return the text of the column's header with name and type; "None" for {@code ""}; the ID itself for an unknown stat, such as one of a removed mod or of another server
     */
    public static Component ofStat(String statId, Function<String, Optional<StatColumn>> lookUp) {
        if (statId.isEmpty()) {
            return Component.translatable("scoreline.picker.none");
        }
        Optional<StatColumn> lookedUp = lookUp.apply(statId);
        if (lookedUp.isPresent()) {
            return lookedUp.get().header(ColumnHeaderStyle.NAME_AND_TYPE, StatText::component,
                    (name, type) -> Component.translatable(StatColumn.NAME_AND_TYPE_KEY, name.component(), type.component()));
        }
        else {
            return Component.literal(statId);
        }
    }

    /**
     * Tells whether a column's button marks its stat as left out on this server.
     *
     * @param statId the column's stat ID, or {@code ""} for a column without a stat
     * @param lookUp finds a stat's column; empty for a stat neither the game nor the server has
     * @param hasServerStats whether the stats of a server with Scoreline are known
     * @return true only for a stat while the server's stats are known and neither the game nor the server has it
     */
    public static boolean isLeftOut(String statId, Function<String, Optional<StatColumn>> lookUp, boolean hasServerStats) {
        if (statId.isEmpty() || !hasServerStats) {
            return false;
        }
        return lookUp.apply(statId).isEmpty();
    }
}
