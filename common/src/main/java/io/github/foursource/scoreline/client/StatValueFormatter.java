package io.github.foursource.scoreline.client;

/**
 * Turns a stat value into the text a column or an axis shows. There is one for each form of a value, such as a count or a time, and one that adds a unit to another.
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
