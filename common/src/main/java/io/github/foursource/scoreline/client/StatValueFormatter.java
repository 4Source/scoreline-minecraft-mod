package io.github.foursource.scoreline.client;

/**
 * Turns a stat value into the text a column or an axis shows. {@link CountFormat} and {@link TimeFormat} are the built-in ones; from v0.6, a mod's own formatting code is one too.
 */
@FunctionalInterface
public interface StatValueFormatter {
    /**
     * Writes one value.
     *
     * @param value the stat's value, in the stat's own unit (ticks for a time)
     * @return the text to show
     */
    String format(long value);
}
