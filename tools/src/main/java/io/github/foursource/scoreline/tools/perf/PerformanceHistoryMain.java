package io.github.foursource.scoreline.tools.perf;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;

/**
 * The command line of the benchmarks' history, one command per step.
 * <ul>
 * <li>{@code code <class folder> <output file>}: writes the fingerprint of every compiled benchmark, one per line: qualified method, tab, fingerprint.</li>
 * <li>{@code run <perf folder> <baseline> <commit> <output file>}: reduces the rounds that {@code compare-performance.sh} left in {@code build/perf} to one small file. The baseline is a release's
 * name or a nightly run's baseline commit.</li>
 * </ul>
 * Exit codes: 0 when the command did its work, 2 on wrong arguments or unreadable input; nothing is written then.
 */
public final class PerformanceHistoryMain {
    /** The command did its work. */
    static final int OK = 0;
    /** Wrong arguments or unreadable input. */
    static final int BAD_INPUT = 2;

    static final String USAGE = """
            usage: PerformanceHistoryMain <command>
              code <class folder> <output file>
              run <perf folder> <baseline> <commit> <output file>""";

    /** Written by {@code compare-performance.sh} when each version ran its own benchmarks. */
    static final String FALLBACK_MARKER = "fallback";
    /** The fingerprints next to each version's rounds. */
    static final String CODE_FILE = "benchmarks.txt";

    private PerformanceHistoryMain() {}

    /**
     * Runs one command.
     *
     * @param args the command and its arguments
     * @param out where results go
     * @param err where errors go
     * @return the exit code
     */
    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            // The number of arguments is part of the command, so none can be missing or left over
            switch (args.length == 0 ? "" : args[0] + " " + (args.length - 1)) {
            case "code 2" -> writeCode(Path.of(args[1]), Path.of(args[2]));
            case "run 4" -> writeRun(Path.of(args[1]), args[2], args[3], Path.of(args[4]));
            default -> throw new IllegalArgumentException(USAGE);
            }
            return OK;
        }
        catch (PerfInputException | NoSuchAlgorithmException | IllegalArgumentException e) {
            err.println(e.getMessage());
        }
        catch (IOException e) {
            err.println("cannot read or write " + e.getMessage() + ": " + e.getClass().getSimpleName());
        }
        return BAD_INPUT;
    }

    /**
     * Writes the fingerprints of a version's benchmarks.
     *
     * @param classFolder the compiled benchmark classes
     * @param output the file to write
     * @throws PerfInputException if the folder holds no benchmark
     * @throws IOException if a file cannot be read or written
     * @throws NoSuchAlgorithmException never: every Java runtime has SHA-256
     */
    private static void writeCode(Path classFolder, Path output) throws PerfInputException, IOException, NoSuchAlgorithmException {
        // Lines end with \n on every system
        StringBuilder lines = new StringBuilder();
        BenchmarkCode.fingerprints(classFolder).forEach((method, fingerprint) -> lines.append(method).append('\t').append(fingerprint).append('\n'));
        Files.writeString(output, lines, StandardCharsets.UTF_8);
    }

    /**
     * Reads what {@link #writeCode} wrote for one version.
     *
     * @param version the version's folder
     * @return the fingerprints by qualified method
     * @throws IOException if the file cannot be read
     */
    private static Map<String, String> readCode(Path version) throws IOException {
        Map<String, String> code = new HashMap<>();
        for (String line : Files.readAllLines(version.resolve(CODE_FILE), StandardCharsets.UTF_8)) {
            String[] parts = line.split("\t", 2);
            code.put(parts[0], parts[1]);
        }
        return code;
    }

    /**
     * Reduces a comparison's rounds to a run file.
     *
     * @param perf the folder with {@code baseline}, {@code new} and perhaps the marker
     * @param baseline what the new code was measured against
     * @param commit the measured commit
     * @param output the file to write
     * @throws PerfInputException if a version has no results
     * @throws IOException if a file cannot be read or written
     */
    private static void writeRun(Path perf, String baseline, String commit, Path output) throws PerfInputException, IOException {
        Path before = perf.resolve("baseline");
        Path after = perf.resolve("new");
        PerformanceRun run = PerformanceRun.of(baseline, commit, Files.exists(perf.resolve(FALLBACK_MARKER)), PerfCompareMain.readRounds(before), PerfCompareMain.readRounds(after), readCode(before),
                readCode(after));
        if (run.measurements().isEmpty()) {
            throw new PerfInputException(perf + ": no round has results", null);
        }
        Files.writeString(output, run.toJson(), StandardCharsets.UTF_8);
    }
}
