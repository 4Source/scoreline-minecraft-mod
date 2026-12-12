package io.github.foursource.scoreline.client;

/**
 * How a distance, counted in centimeters, is written. The decimal mark is a point whatever the game's language, as in vanilla's statistics screen.
 */
public enum DistanceFormat implements StatValueFormatter {
    /**
     * In kilometers above half a kilometer, in metres above half a metre, otherwise in centimeters, as vanilla's {@code StatFormatter.DISTANCE}: {@code 1234.57 km}, {@code 0.51 m}, {@code 50 cm}.
     * Integers only, so no {@code long} loses digits. An exact half of the last digit rounds up, where vanilla may round down.
     */
    METRIC {
        @Override
        public String format(long value) {
            StringBuilder builder = new StringBuilder(16);
            if (value < 0) {
                builder.append('-');
            }
            // Long.MIN_VALUE stays negative here, but read as unsigned it is the right magnitude; hence the unsigned operations below
            long centimeters = Math.abs(value);

            if (Long.compareUnsigned(centimeters, 50_000) > 0) {
                // Hundredths of a kilometre are 1,000 cm
                long hundredths = Long.divideUnsigned(centimeters, 1000);
                if (Long.remainderUnsigned(centimeters, 1000) >= 500) {
                    hundredths++; // round half up
                }
                appendHundredths(builder, hundredths);
                builder.append(" km");
            }
            else if (centimeters > 50) {
                // Hundredths of a metre are the centimeters themselves
                appendHundredths(builder, centimeters);
                builder.append(" m");
            }
            else {
                builder.append(centimeters).append(" cm");
            }

            return builder.toString();
        }
    };

    /**
     * Appends a value given in hundredths as {@code whole.ff}, for example 1234567 as {@code 12345.67}.
     *
     * @param builder the text so far
     * @param hundredths the value in hundredths of its unit, not negative
     */
    private static void appendHundredths(StringBuilder builder, long hundredths) {
        builder.append(hundredths / 100).append('.');
        long fraction = hundredths % 100;
        if (fraction < 10) {
            builder.append('0'); // 5 hundredths are ".05", not ".5"
        }
        builder.append(fraction);
    }
}
