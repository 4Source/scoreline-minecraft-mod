package io.github.foursource.scoreline.client.ui.text;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * How a stat column writes its values: exactly as vanilla's statistics screen does ({@code net.minecraft.stats.StatFormatter}), with the same thresholds, decimals, units and locales.
 */
public enum StatValueFormat {
    /** A plain number with grouped digits, for example {@code 1,234}. */
    COUNT {
        @Override
        public String format(long value) {
            return COUNT_FORMAT.format(value);
        }
    },
    /** A duration in ticks, written in seconds, minutes, hours, days or years, for example {@code 1.50 h}. */
    TIME {
        @Override
        public String format(long value) {
            // Computed in double, as vanilla does, so a long beyond the int range is not cut.
            double seconds = value / 20.0;
            double minutes = seconds / 60.0;
            double hours = minutes / 60.0;
            double days = hours / 24.0;
            double years = days / 365.0;
            // Strictly more than half: exactly half a unit is still written in the next smaller one.
            if (years > 0.5) {
                return DECIMAL_FORMAT.format(years) + " y";
            }
            else if (days > 0.5) {
                return DECIMAL_FORMAT.format(days) + " d";
            }
            else if (hours > 0.5) {
                return DECIMAL_FORMAT.format(hours) + " h";
            }
            else if (minutes > 0.5) {
                return DECIMAL_FORMAT.format(minutes) + " min";
            }
            else {
                // Vanilla writes seconds as a plain double, without DECIMAL_FORMAT: 0 ticks is "0.0 s", 19 ticks "0.95 s".
                return seconds + " s";
            }
        }
    };

    /**
     * Writes one value as vanilla's statistics screen shows it.
     *
     * @param value the stat's value; ticks for {@link #TIME}
     * @return the formatted value
     */
    public abstract String format(long value);

    /** Vanilla's {@code StatFormatter.DEFAULT}: whole numbers, grouped with US separators whatever the game's language. */
    private static final NumberFormat COUNT_FORMAT = NumberFormat.getIntegerInstance(Locale.US);

    /** Vanilla's {@code StatFormatter.DECIMAL_FORMAT}: two decimals with a dot, no grouping. */
    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("########0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));
}
