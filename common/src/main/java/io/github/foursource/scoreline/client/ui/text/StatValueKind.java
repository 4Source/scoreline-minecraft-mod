package io.github.foursource.scoreline.client.ui.text;

/**
 * What kind of value a stat column holds. It formats nothing: {@link StatFormatters} picks the formatter for a kind from the player's settings.
 */
public enum StatValueKind {
    /** A number of times something happened, for example deaths. */
    COUNT,
    /** A distance in centimeters, for example walked. */
    DISTANCE,
    /** An amount in tenths, for example damage dealt. */
    TENTHS,
    /** A duration in ticks, for example play time. */
    TIME;
}
