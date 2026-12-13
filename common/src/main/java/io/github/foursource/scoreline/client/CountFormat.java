package io.github.foursource.scoreline.client;

import java.text.NumberFormat;
import java.util.Locale;

/** How a count is written. Runs on the client thread only: the shared {@link NumberFormat} is not thread-safe. */
public enum CountFormat implements StatValueFormatter {
    /** Whole numbers grouped with US separators whatever the game's language, as vanilla's {@code StatFormatter.DEFAULT}: {@code 1,234}. */
    GROUPED {
        @Override
        public String format(long value) {
            return GROUPED_FORMAT.format(value);
        }
    },
    /** A value counted in tenths, with two decimals and no grouping, as vanilla's {@code StatFormatter.DIVIDE_BY_TEN}: 12,345 is {@code 1234.50}. Integers only, so every {@code long} is exact. */
    TENTHS {
        @Override
        public String format(long value) {
            StringBuilder builder = new StringBuilder();
            // From the value itself: the whole part of -7 is 0, which has no sign
            if (value < 0) {
                builder.append("-");
            }
            builder.append(Math.abs(value / 10));
            builder.append(".");
            builder.append(Math.abs(value % 10));
            builder.append(0);
            return builder.toString();
        }
    };

    /** Vanilla's {@code StatFormatter.DEFAULT}. */
    private static final NumberFormat GROUPED_FORMAT = NumberFormat.getIntegerInstance(Locale.US);
}
