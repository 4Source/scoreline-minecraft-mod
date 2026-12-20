package io.github.foursource.scoreline.client.ui.text;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.CountFormat;
import io.github.foursource.scoreline.client.DecimalsFormat;
import io.github.foursource.scoreline.client.DistanceFormat;
import io.github.foursource.scoreline.client.StatValueFormatter;
import io.github.foursource.scoreline.client.UnitFormat;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;

/**
 * Gives the formatter for a {@link ValueFormat} from the player's current choices, so the views never read the settings themselves.
 * <p>
 * It holds the settings and reads them on each call, so a change in the settings screen applies from the next frame. The same format gives the same object as long as the settings stay, as the list
 * makes a cell's text again when its formatter is another object. Used on the client thread only.
 */
public class StatFormatters {
    /** The player's choices, read on each call. */
    private final ClientSettings settings;
    /** Gives a unit's text in the game's language, handed to each unit format. */
    private final Function<StatText, String> translate;
    /** The decimals and unit formats made so far, kept until the game closes: only formats of shown columns are asked for, so they stay few. */
    private final Map<ValueFormat, StatValueFormatter> cache;

    /**
     * Creates the formatters for the given settings.
     *
     * @param settings the client's settings, read on each call of {@link #formatterFor}
     * @param translate gives a text in the game's language as the language file has it, for the units
     */
    public StatFormatters(ClientSettings settings, Function<StatText, String> translate) {
        this.settings = settings;
        this.translate = translate;
        this.cache = new HashMap<>();
    }

    /**
     * The formatter for a format, as the player's settings stand now.
     *
     * @param format how a column's values are written
     * @return the formatter to write that column's values with
     */
    public StatValueFormatter formatterFor(ValueFormat format) {
        return switch (format.form()) {
        case NUMBER -> format.unit() == null ? CountFormat.GROUPED : cache.computeIfAbsent(format, this::create);
        case DECIMALS -> cache.computeIfAbsent(format, this::create);
        // Never kept, as the player can change the time format. A unit is ignored here and for distances, as both write their own
        case TIME -> settings.get(ClientSettings.TIME_FORMAT);
        case DISTANCE -> DistanceFormat.METRIC;
        };
    }

    /**
     * Makes the formatter for a number, with or without decimals and a unit.
     *
     * @param format a format of the form {@link Form#NUMBER} or {@link Form#DECIMALS}
     * @return a formatter for the number, inside a {@link UnitFormat} when the format has a unit
     */
    private StatValueFormatter create(ValueFormat format) {
        StatValueFormatter number = format.form() == Form.DECIMALS ? new DecimalsFormat(format.decimalPlaces()) : CountFormat.GROUPED;
        return format.unit() == null ? number : new UnitFormat(number, format.unit(), translate);
    }
}
