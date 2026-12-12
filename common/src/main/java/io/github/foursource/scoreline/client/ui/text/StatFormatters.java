package io.github.foursource.scoreline.client.ui.text;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.CountFormat;
import io.github.foursource.scoreline.client.DistanceFormat;
import io.github.foursource.scoreline.client.StatValueFormatter;

/**
 * Picks the formatter for a kind of stat value from the player's current choices, so the views never read the settings themselves.
 * <p>
 * It holds the settings and reads them on each call, so no kind receives a choice it does not use, and a change in the settings screen applies from the next frame. Returns shared constants, so a call
 * allocates nothing. Used on the client thread only.
 */
public class StatFormatters {
    /** The player's choices, read on each call. */
    private final ClientSettings settings;

    /**
     * Creates the formatters for the given settings.
     *
     * @param settings the client's settings, read on each call of {@link #formatterFor}
     */
    public StatFormatters(ClientSettings settings) {
        this.settings = settings;
    }

    /**
     * The formatter for a kind of value, as the player's settings stand now.
     *
     * @param kind what kind of value a column holds
     * @return the formatter to write that column's values with
     */
    public StatValueFormatter formatterFor(StatValueKind kind) {
        return switch (kind) {
        case COUNT -> CountFormat.GROUPED;
        case TIME -> settings.get(ClientSettings.TIME_FORMAT);
        case DISTANCE -> DistanceFormat.METRIC;
        case TENTHS -> CountFormat.TENTHS;
        };
    }
}
