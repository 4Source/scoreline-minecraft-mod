package io.github.foursource.scoreline.client;

import java.util.Optional;
import java.util.function.Function;

import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.UnitText;

/**
 * Writes a number with a unit, such as {@code 12 coins} or {@code $12}. The unit's text decides where the number stands. The number may be a whole one or have decimals; times and distances write
 * their own units.
 *
 * @param number writes the number: {@link CountFormat} or {@link DecimalsFormat}
 * @param unit the unit's text, with {@code %s} in the number's place
 * @param translate gives a text in the game's language as the language file has it, {@code %s} included; asked on every call, so a kept format follows a change of the language
 */
public record UnitFormat(StatValueFormatter number, StatText unit, Function<StatText, String> translate) implements StatValueFormatter {

    @Override
    public String format(long value) {
        String numberFormat = number.format(value);
        String unitFormat = translate.apply(unit);
        Optional<UnitText> text = UnitText.parse(unitFormat);
        if (text.isPresent()) {
            return text.get().around(numberFormat);
        }
        // A resource pack's text may lack the number's place, and without any text translate gives the key: better no unit than no number
        return numberFormat;
    }
}
