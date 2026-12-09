package io.github.foursource.scoreline.client;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * How time stats are written: the player's choice, and each choice writes a duration given in ticks. Plain Java, so the client's settings can hold it without importing the TAB view.
 * <p>
 * Runs on the client thread only: the shared {@link DecimalFormat} is not thread-safe.
 */
public enum TimeFormat implements StatValueFormatter {
    /**
     * Whole units, each with its letter: {@code 01 h 30 m 00 s} below a day, {@code 364 d 23 h} below a year, {@code 2 y 147 d} from a year on, the years grouped. A negative duration gets a leading
     * minus.
     */
    LABELED {
        @Override
        public String format(long value) {
            StringBuilder builder = new StringBuilder(16);
            long totalSeconds = appendSignAndGetMagnitude(builder, value);
            long seconds = totalSeconds % 60;
            long minutes = totalSeconds / 60 % 60;
            long hours = totalSeconds / 3_600 % 24;
            long days = totalSeconds / SECONDS_PER_DAY % 365;
            long years = totalSeconds / SECONDS_PER_YEAR;

            if (years > 0) {
                builder.append(CountFormat.GROUPED.format(years));
                builder.append(" y ");
                builder.append(CountFormat.GROUPED.format(days));
                builder.append(" d");
                return builder.toString();
            }
            else if (days > 0) {
                builder.append(CountFormat.GROUPED.format(days));
                builder.append(" d ");
                appendTwoDigits(builder, hours);
                builder.append(" h");
                return builder.toString();
            }
            else {
                appendTwoDigits(builder, hours);
                builder.append(" h ");
                appendTwoDigits(builder, minutes);
                builder.append(" m ");
                appendTwoDigits(builder, seconds);
                builder.append(" s");
                return builder.toString();
            }
        }
    },
    /**
     * Elapsed time as a stopwatch writes it: {@code 01:30:00}. The hours keep counting past a day ({@code 76:05:06}) and are grouped from a thousand on ({@code 8,760:00:00}). A negative duration gets
     * a leading minus.
     */
    DIGITAL {
        @Override
        public String format(long value) {
            StringBuilder builder = new StringBuilder(16);
            long totalSeconds = appendSignAndGetMagnitude(builder, value);
            long seconds = totalSeconds % 60;
            long minutes = totalSeconds / 60 % 60;
            long hours = totalSeconds / 3_600;

            appendTwoDigits(builder, hours);
            builder.append(":");
            appendTwoDigits(builder, minutes);
            builder.append(":");
            appendTwoDigits(builder, seconds);
            return builder.toString();
        }
    },
    /** As vanilla's statistics screen: the largest unit of which there is more than half, with two decimals, for example {@code 1.50 h}. */
    DECIMAL {
        @Override
        public String format(long value) {
            StringBuilder builder = new StringBuilder(16);
            // Computed in double, as vanilla does, so a long beyond the int range is not cut.
            double seconds = appendSignAndGetMagnitude(builder, (double) value);
            double minutes = seconds / 60.0;
            double hours = minutes / 60.0;
            double days = hours / 24.0;
            double years = days / 365.0;
            // Strictly more than half: exactly half a unit is still written in the next smaller one.
            if (years > 0.5) {
                builder.append(DECIMAL_FORMAT.format(years)).append(" y");
            }
            else if (days > 0.5) {
                builder.append(DECIMAL_FORMAT.format(days)).append(" d");
            }
            else if (hours > 0.5) {
                builder.append(DECIMAL_FORMAT.format(hours)).append(" h");
            }
            else if (minutes > 0.5) {
                builder.append(DECIMAL_FORMAT.format(minutes)).append(" min");
            }
            else {
                // Vanilla writes seconds as a plain double, without DECIMAL_FORMAT: 0 ticks is "0.0 s", 19 ticks "0.95 s".
                builder.append(seconds).append(" s");
            }
            return builder.toString();
        }
    };

    /** Vanilla's {@code StatFormatter.DECIMAL_FORMAT}: two decimals with a dot, no grouping. */
    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("########0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));

    /** Seconds in a day. */
    private static final long SECONDS_PER_DAY = 86_400;
    /** Seconds in a year of 365 days, as vanilla counts years. */
    private static final long SECONDS_PER_YEAR = 365 * SECONDS_PER_DAY;

    /**
     * Writes a minus for a negative duration of at least one whole second, and returns the magnitude in whole seconds. Divides before taking the magnitude, so {@code Long.MIN_VALUE} stays in range;
     * -19 ticks are 0 seconds and get no minus.
     *
     * @param text the text the minus is written to
     * @param ticks the duration in ticks
     * @return the duration's magnitude in whole seconds
     */
    private static long appendSignAndGetMagnitude(StringBuilder text, long ticks) {
        long seconds = ticks / 20;
        if (seconds < 0) {
            text.append('-');
            return -seconds;
        }
        return seconds;
    }

    /**
     * Writes a minus for a negative duration, and returns its magnitude in seconds, fraction included. Unlike the {@code long} overload, it keeps the fraction, so −19 ticks are 0.95 seconds and get a
     * minus. Zero gets no minus. Exact enough for {@code Long.MIN_VALUE}, since a {@code double} has no overflow on negation.
     *
     * @param text the text the minus is written to
     * @param ticks the duration in ticks
     * @return the duration's magnitude in seconds
     */
    private static double appendSignAndGetMagnitude(StringBuilder text, double ticks) {
        double seconds = ticks / 20;
        if (seconds < 0) {
            text.append('-');
            return -seconds;
        }
        return seconds;
    }

    /**
     * Appends a field of a duration with at least two digits: 5 → "05", 42 → "42". From a thousand on, the field is grouped like every count ("8,760").
     *
     * @param builder the text the field is appended to
     * @param value the field's value, never negative
     */
    private static void appendTwoDigits(StringBuilder builder, long value) {
        if (value < 10) {
            builder.append('0');
        }
        builder.append(CountFormat.GROUPED.format(value));
    }
}
