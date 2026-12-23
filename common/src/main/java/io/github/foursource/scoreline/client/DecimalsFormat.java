package io.github.foursource.scoreline.client;

/**
 * Writes a number with a fixed number of decimal places. The value counts the smallest place: with two places, 123,456 is {@code 1,234.56}. The whole part is grouped and the decimal mark is a point
 * whatever the game's language, as for counts.
 *
 * @param places the digits after the decimal mark, from 1 to 9
 */
public record DecimalsFormat(int places) implements StatValueFormatter {
    /**
     * Checks the number of places once, so {@link #format} can rely on it.
     *
     * @param places the digits after the decimal mark, from 1 to 9
     * @throws IllegalArgumentException when {@code places} is below 1 or above 9
     */
    public DecimalsFormat {
        if (places < 1 || places > 9) {
            throw new IllegalArgumentException("decimal places must be from 1 to 9, was " + places);
        }
    }

    @Override
    public String format(long value) {
        StringBuilder builder = new StringBuilder(16);
        if (value < 0) {
            builder.append('-');
        }
        // Long.MIN_VALUE stays negative here, but read as unsigned it is the right magnitude; hence the unsigned operations below
        long absolute = Math.abs(value);
        long scale = Math.powExact(10, places);

        builder.append(CountFormat.GROUPED.format(Long.divideUnsigned(absolute, scale)));
        builder.append(".");
        String decimals = Long.toString(Long.remainderUnsigned(absolute, scale));
        builder.append("0".repeat(places - decimals.length()));
        builder.append(decimals);

        return builder.toString();
    }

}
