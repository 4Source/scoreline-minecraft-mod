package io.github.foursource.scoreline.net.wire;

import java.util.Optional;

/**
 * What stands around a number with a unit, such as {@code $} before it or {@code  coins} after it.
 * <p>
 * A unit's text holds the number's place as {@code %s}, so each translation decides on which side the unit stands. The server checks the mods' texts with this class and the client its own
 * translations, so both refuse the same ones.
 *
 * @param before the text before the number; empty for none
 * @param after the text after the number; empty for none
 */
public record UnitText(String before, String after) {
    /**
     * Splits a unit's text at the number's place.
     *
     * @param text the text with exactly one {@code %s}, in which {@code %%} stands for a percent sign
     * @return what stands around the number, or empty for a text without {@code %s}, with several, or with any other {@code %}
     */
    public static Optional<UnitText> parse(String text) {
        StringBuilder before = new StringBuilder();
        StringBuilder after = new StringBuilder();
        // Where the characters go: to the text before the number until its place is found
        StringBuilder current = before;
        boolean isAfterPercent = false;
        for (char c : text.toCharArray()) {
            if (!isAfterPercent && c == '%') {
                isAfterPercent = true;
                continue;
            }
            if (isAfterPercent && c == 's' && current == before) {
                current = after;
            }
            else if (isAfterPercent && c != '%') {
                return Optional.empty();
            }
            else {
                current.append(c);
            }
            isAfterPercent = false;
        }
        return isAfterPercent || current == before ? Optional.empty() : Optional.of(new UnitText(before.toString(), after.toString()));
    }

    /**
     * Puts the unit around a number.
     *
     * @param number the written number
     * @return the number with the unit
     */
    public String around(String number) {
        return before + number + after;
    }
}
