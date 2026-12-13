package io.github.foursource.scoreline.tools.perf;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The names that identify one benchmark method, all taken from the code. Not called {@code Benchmark}, because JMH's annotation of that name appears next to it.
 *
 * @param id the benchmark's ID, for example {@code b03}; never used again for another benchmark
 * @param name the method's name without the ID, in words, for example {@code typical frame}
 * @param className the simple class name without the ending {@code Benchmark}
 * @param packageName the package below the mod's own, for example {@code client.ui.tabview}
 */
public record BenchmarkName(String id, String name, String className, String packageName) {
    /** The mod's own package, which every benchmark's package starts with. */
    private static final String ROOT_PACKAGE = "io.github.foursource.scoreline.";
    /** A qualified method: package, class and {@code b<digits>_<name>}. */
    private static final Pattern QUALIFIED = Pattern.compile("(.+)\\.(\\w+)\\.(b\\d{2,})_(\\w+)");
    /** Where a new word starts inside a camel-case name. */
    private static final Pattern WORD_START = Pattern.compile("(?<=[a-z0-9])(?=[A-Z])");
    /** The headings of the known packages; a package also stands for those below it. */
    private static final Map<String, String> AREAS = Map.of("client.ui.tabview", "TAB list", "client.ui.text", "Texts", "client", "Client", "net", "Network", "server", "Server");

    /**
     * Reads the names from a benchmark's qualified method name.
     *
     * @param qualifiedMethod package, class and method, for example {@code io.github.foursource.scoreline.client.ui.tabview.TabViewFrameBenchmark.b03_typicalFrame}
     * @return the names
     * @throws IllegalArgumentException if the method does not start with an ID, so it could not have a history
     */
    public static BenchmarkName of(String qualifiedMethod) {
        Matcher matcher = QUALIFIED.matcher(qualifiedMethod);
        if (!matcher.matches()) {
            throw new IllegalArgumentException(qualifiedMethod + " does not start with an ID such as b03_");
        }
        String name = WORD_START.matcher(matcher.group(4)).replaceAll(" ").toLowerCase(Locale.ROOT);
        return new BenchmarkName(matcher.group(3), name, matcher.group(2).replaceFirst("Benchmark$", ""), matcher.group(1).replace(ROOT_PACKAGE, ""));
    }

    /** @return the heading this benchmark is listed under: that of the longest known package it is in, or its own package */
    public String area() {
        return AREAS.keySet().stream().filter(known -> (packageName + ".").startsWith(known + ".")).max(Comparator.comparingInt(String::length)).map(AREAS::get).orElse(packageName);
    }
}
