package io.github.foursource.scoreline.client.ui.text;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

import io.github.foursource.scoreline.client.CountFormat;
import io.github.foursource.scoreline.client.DecimalsFormat;
import io.github.foursource.scoreline.client.DistanceFormat;
import io.github.foursource.scoreline.client.StatValueFormatter;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.client.UnitFormat;
import io.github.foursource.scoreline.net.wire.StatText;

/**
 * Formatting one stat value, which the TAB view does once per player and stat column every frame. The frame's own benchmark formats only hours of playtime, so the other branches are measured here.
 */
@State(Scope.Thread)
public class StatValueFormatBenchmark {
    /**
     * One branch of the decimal time format or of the distance format, the longest count or the longest number with a decimal place; only {@link #b06_formatEveryBranch} takes it, so B-05 runs once.
     */
    @State(Scope.Thread)
    public static class Branch {
        @Param({ "seconds", "minutes", "hours", "days", "years", "largestCount", "centimetres", "metres", "kilometres", "decimals" })
        public String branch;

        StatValueFormatter formatter;
        long value;

        @Setup
        public void setUp() {
            // The largest value of each decimal time and distance unit before the next one takes over, the longest COUNT, the longest distance and the longest number with a decimal place
            switch (branch) {
            case "seconds" -> set(TimeFormat.DECIMAL, 19, " s");
            case "minutes" -> set(TimeFormat.DECIMAL, 1_199, " min");
            case "hours" -> set(TimeFormat.DECIMAL, 71_999, " h");
            case "days" -> set(TimeFormat.DECIMAL, 1_727_999, " d");
            // Vanilla stops counting at Integer.MAX_VALUE, about 3.4 years
            case "years" -> set(TimeFormat.DECIMAL, Integer.MAX_VALUE, " y");
            case "largestCount" -> set(CountFormat.GROUPED, Long.MAX_VALUE, "807");
            case "centimetres" -> set(DistanceFormat.METRIC, 50, " cm");
            case "metres" -> set(DistanceFormat.METRIC, 50_000, " m");
            case "kilometres" -> set(DistanceFormat.METRIC, Long.MAX_VALUE, " km");
            case "decimals" -> set(new DecimalsFormat(1), Long.MIN_VALUE, "580.8");
            default -> throw new IllegalStateException("unknown branch " + branch);
            }
        }

        /** Sets the input and checks that it takes the branch it is named after, so a change to the thresholds cannot quietly move it to another one. */
        private void set(StatValueFormatter formatter, long value, String expectedEnd) {
            this.formatter = formatter;
            this.value = value;
            if (!formatter.format(value).endsWith(expectedEnd)) {
                throw new IllegalStateException(branch + ": " + formatter.format(value) + " does not end in \"" + expectedEnd + "\"");
            }
        }
    }

    /** About an hour and a half of playtime ("1.50 h", "01 h 30 m 00 s", "01:30:00"). */
    private long playTime;
    /** A few deaths. */
    private long deaths;
    /** An amount of money, in hundredths of a coin. */
    private long balance;
    /** Writes {@link #balance}: "1,234.56 coins". */
    private StatValueFormatter coins;
    /** The longest amount with nine decimal places whose decimals need the most zeros in front. */
    private long longestBalance;
    /** Writes {@link #longestBalance}: "-9,223,372,036.000000001 coins". */
    private StatValueFormatter nanoCoins;

    @Setup
    public void setUp() {
        playTime = 108_000;
        deaths = 12;
        balance = 123_456;
        longestBalance = -9_223_372_036_000_000_001L;
        // The unit's text as the server sent it, for a player without the mod
        StatText unit = new StatText("examplemod.unit.coins", "%s coins");
        coins = new UnitFormat(new DecimalsFormat(2), unit, StatText::fallback);
        nanoCoins = new UnitFormat(new DecimalsFormat(9), unit, StatText::fallback);
        check(coins.format(balance), "1,234.56 coins");
        check(nanoCoins.format(longestBalance), "-9,223,372,036.000000001 coins");
    }

    /**
     * Checks a text before it is measured, so a unit that is refused cannot quietly measure the number alone.
     *
     * @param actual the text
     * @param expected what it should be
     */
    private static void check(String actual, String expected) {
        if (!actual.equals(expected)) {
            throw new IllegalStateException(actual + " is not \"" + expected + "\"");
        }
    }

    // B-05: a formatter created per call (new DecimalFormat, NumberFormat.getIntegerInstance), which costs more than the formatting itself
    @Benchmark
    public void b05_formatRow(Blackhole blackhole) {
        blackhole.consume(TimeFormat.DECIMAL.format(playTime));
        blackhole.consume(CountFormat.GROUPED.format(deaths));
    }

    // B-06: one branch made slower alone (the seconds through String.format, the years computing every unit again), grouping by string inserts, the decimal format created per call, or
    // BigDecimal or String.format for the decimals
    @Benchmark
    public String b06_formatEveryBranch(Branch input) {
        return input.formatter.format(input.value);
    }

    /** One branch of the labeled and digital time formats; only B-35 and B-36 take it, so B-34 runs once. */
    @State(Scope.Thread)
    public static class TimeBranch {
        @Param({ "hours", "days", "years", "negativeYears" })
        public String branch;

        long value;

        @Setup
        public void setUp() {
            // The largest value below a day, the largest whole day count below a year, and both ends of long, which group the years
            switch (branch) {
            case "hours" -> set(86_399L * 20, "23 h 59 m 59 s", "23:59:59");
            case "days" -> set(364L * 86_400 * 20, "364 d 00 h", "8,736:00:00");
            case "years" -> set(Long.MAX_VALUE, "14,623,560,433 y 320 d", "128,102,389,400,760:46:30");
            case "negativeYears" -> set(Long.MIN_VALUE, "-14,623,560,433 y 320 d", "-128,102,389,400,760:46:30");
            default -> throw new IllegalStateException("unknown branch " + branch);
            }
        }

        /** Sets the input and checks that both formats write it as the branch it is named after, so a change to the formats cannot quietly move it to another one. */
        private void set(long value, String labeled, String digital) {
            this.value = value;
            check(TimeFormat.LABELED, labeled);
            check(TimeFormat.DIGITAL, digital);
        }

        private void check(TimeFormat timeFormat, String expected) {
            String actual = timeFormat.format(value);
            if (!actual.equals(expected)) {
                throw new IllegalStateException(branch + " in " + timeFormat + ": " + actual + " is not \"" + expected + "\"");
            }
        }
    }

    // B-34: a formatter or String.format per call, or the units computed by repeated division chains per digit; once per player and time column every frame, so a small regression multiplies
    @Benchmark
    public String b34_formatLabeledTime() {
        return TimeFormat.LABELED.format(playTime);
    }

    // B-35: the grouped years built through an intermediate BigDecimal or by string concatenation in a loop, or the minus handled by a second pass
    @Benchmark
    public String b35_formatLabeledTimeBranches(TimeBranch input) {
        return TimeFormat.LABELED.format(input.value);
    }

    // B-36: the clock built with String.format, or the digital format splitting the units again instead of sharing the labeled format's
    @Benchmark
    public String b36_formatDigitalTimeBranches(TimeBranch input) {
        return TimeFormat.DIGITAL.format(input.value);
    }

    // B-47: a DecimalFormat created per call, or the unit's text split more than once
    @Benchmark
    public String b47_formatDecimalsWithUnit() {
        return coins.format(balance);
    }

    // B-48: the padding built by joining one zero at a time, or BigDecimal for a long number; B-41's values are too short to show it
    @Benchmark
    public String b48_formatLongestDecimalsWithUnit() {
        return nanoCoins.format(longestBalance);
    }
}
