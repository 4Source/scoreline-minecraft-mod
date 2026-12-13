package io.github.foursource.scoreline.tools.perf;

import java.math.BigInteger;
import java.util.regex.Pattern;

/**
 * One line of the benchmarks' history: a benchmark with one set of parameter values. Ordered by the ID's number, then by the parameters, with the numbers in them by their value.
 *
 * @param name the benchmark's names
 * @param parameters the parameter values as {@link JmhResults} writes them, for example {@code players=50}; empty without parameters
 */
public record BenchmarkVariant(BenchmarkName name, String parameters) implements Comparable<BenchmarkVariant> {
    /** A number inside a key. */
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    /** More digits than any ID or parameter value has. */
    private static final String PADDED = "%020d";

    /** @return what identifies the line, for example {@code b03[players=50]}; without the class, so a benchmark that moves keeps its line */
    public String key() {
        return parameters.isEmpty() ? name.id() : name.id() + "[" + parameters + "]";
    }

    @Override
    public int compareTo(BenchmarkVariant other) {
        return sortable(key()).compareTo(sortable(other.key()));
    }

    /**
     * Makes numbers comparable as text.
     *
     * @param key a key
     * @return the key with every number filled up with zeros
     */
    private static String sortable(String key) {
        return NUMBER.matcher(key).replaceAll(number -> String.format(PADDED, new BigInteger(number.group())));
    }
}
