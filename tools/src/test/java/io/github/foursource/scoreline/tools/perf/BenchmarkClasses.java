package io.github.foursource.scoreline.tools.perf;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.tools.ToolProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Compiles small benchmark classes for a test, with source files of their own for JMH's annotations.
 *
 * @param dir the folder for the versions, each in a subfolder
 */
record BenchmarkClasses(Path dir) {
    /**
     * Compiles one version of the benchmarks. The class {@code Outside} and the interface {@code Callback} stand for the mod and go to another folder.
     *
     * @param className the public class's simple name; its package is {@code sample}
     * @param source the source of the benchmark classes
     * @param outsideValue a number in the mod's code
     * @return the folder with the benchmark classes
     */
    Path compile(String className, String source, int outsideValue) throws IOException {
        Path version = Files.createTempDirectory(dir, "version");
        Path mod = javac(version.resolve("mod"), List.of(), Map.of("sample/Callback.java", "package sample; public interface Callback { int callback(); }", //
                "sample/Outside.java", "package sample; public class Outside { public static int value() { return " + outsideValue + "; } public static void callBack(Callback c) {} }", //
                "jmh/Benchmark.java", annotation("Benchmark", ""), //
                "jmh/Setup.java", annotation("Setup", ""), //
                "jmh/TearDown.java", annotation("TearDown", ""), //
                "jmh/Param.java", annotation("Param", "String[] value();")));
        return javac(version.resolve("benchmarks"), List.of("-g", "-cp", mod.toString()), Map.of("sample/" + className + ".java", source));
    }

    private static String annotation(String name, String body) {
        return "package org.openjdk.jmh.annotations; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface " + name + " { " + body + " }";
    }

    private static Path javac(Path folder, List<String> options, Map<String, String> sources) throws IOException {
        List<String> args = new ArrayList<>(options);
        Path classes = Files.createDirectories(folder.resolve("classes"));
        args.addAll(List.of("-d", classes.toString()));
        for (Map.Entry<String, String> source : sources.entrySet()) {
            Path file = folder.resolve(source.getKey());
            Files.createDirectories(file.getParent());
            args.add(Files.writeString(file, source.getValue()).toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)));
        return classes;
    }
}
