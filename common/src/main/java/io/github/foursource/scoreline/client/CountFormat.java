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
    };

    /** Vanilla's {@code StatFormatter.DEFAULT}. */
    private static final NumberFormat GROUPED_FORMAT = NumberFormat.getIntegerInstance(Locale.US);
}
