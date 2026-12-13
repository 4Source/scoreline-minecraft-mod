package io.github.foursource.scoreline.tools.perf;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

/**
 * The command line of the benchmarks' history, one command per step. A date is written as {@code 2026-12-31}.
 * <ul>
 * <li>{@code code <class folder> <output file>}: writes the fingerprint of every compiled benchmark, one per line: qualified method, tab, fingerprint.</li>
 * <li>{@code run <perf folder> <baseline> <commit> <output file>}: reduces the rounds that {@code compare-performance.sh} left in {@code build/perf} to one small file. The baseline is a release's
 * name or a nightly run's baseline commit.</li>
 * <li>{@code start <performance.json> <run file> <baseline's commit> <date>}: starts a history with the old version of a release's run.</li>
 * <li>{@code release <performance.json> <run file> <name> <date>}: adds a release.</li>
 * <li>{@code nightly <performance.json> <run file> <date>}: adds a nightly run.</li>
 * <li>{@code summary <performance.json> <run file> <output file>}: writes what changed most if the run were the next release, as Markdown; the history stays as it is.</li>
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
              run <perf folder> <baseline> <commit> <output file>
              start <performance.json> <run file> <baseline's commit> <date>
              release <performance.json> <run file> <name> <date>
              nightly <performance.json> <run file> <date>
              summary <performance.json> <run file> <output file>""";

    /** Written by {@code compare-performance.sh} when each version ran its own benchmarks. */
    static final String FALLBACK_MARKER = "fallback";
    /** The fingerprints next to each version's rounds. */
    static final String CODE_FILE = "benchmarks.txt";
    /** The name of a release in its own summary, before it has one. */
    private static final String NEXT_RELEASE = "next";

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
            case "start 4" -> start(Path.of(args[1]), readRun(args[2]), args[3], LocalDate.parse(args[4]), out);
            case "release 4" -> {
                PerformanceHistory history = readHistory(args[1]);
                save(Path.of(args[1]), history, history.withRelease(readRun(args[2]), args[3], LocalDate.parse(args[4])), out);
            }
            case "nightly 3" -> {
                PerformanceHistory history = readHistory(args[1]);
                save(Path.of(args[1]), history, history.withNightly(readRun(args[2]), LocalDate.parse(args[3])), out);
            }
            case "summary 3" -> {
                PerformanceHistory history = readHistory(args[1]);
                // A file, because a console on Windows loses the signs
                Files.writeString(Path.of(args[3]), ReleaseSummary.markdown(history.withRelease(readRun(args[2]), NEXT_RELEASE, history.points().getLast().date())), StandardCharsets.UTF_8);
            }
            default -> throw new IllegalArgumentException(USAGE);
            }
            return OK;
        }
        catch (PerfInputException | NoSuchAlgorithmException | DateTimeParseException | IllegalArgumentException e) {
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

    private static PerformanceRun readRun(String file) throws IOException {
        return PerformanceRun.fromJson(Files.readString(Path.of(file), StandardCharsets.UTF_8));
    }

    private static PerformanceHistory readHistory(String file) throws IOException {
        return PerformanceHistory.fromJson(Files.readString(Path.of(file), StandardCharsets.UTF_8));
    }

    /**
     * Writes a new history.
     *
     * @param file the file, which must not exist
     * @param run a release's run
     * @param baselineCommit the commit of the run's baseline
     * @param date the date of the run's baseline
     * @param out where the result goes
     * @throws PerfInputException if there is a history already
     * @throws IOException if the file cannot be written
     */
    private static void start(Path file, PerformanceRun run, String baselineCommit, LocalDate date, PrintStream out) throws PerfInputException, IOException {
        if (Files.exists(file)) {
            throw new PerfInputException(file + ": already exists", null);
        }
        save(file, null, PerformanceHistory.start(run, baselineCommit, date), out);
    }

    /**
     * Writes the changed history and says what is new.
     *
     * @param file the history's file
     * @param before the history in it
     * @param after the history to write; the same one if the point was already there
     * @param out where the result goes
     * @throws IOException if the file cannot be written
     */
    private static void save(Path file, PerformanceHistory before, PerformanceHistory after, PrintStream out) throws IOException {
        if (after == before) {
            out.println("already in the history");
            return;
        }
        Files.writeString(file, after.toJson(), StandardCharsets.UTF_8);
        HistoryPoint added = after.points().getLast();
        out.println("added: " + (added.kind() == HistoryPoint.Kind.RELEASE ? added.name() : "nightly run of " + added.commit()) + ", " + added.date() + ", " + added.values().size() + " benchmarks");
    }
}
