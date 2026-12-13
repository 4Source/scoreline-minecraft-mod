package io.github.foursource.scoreline.tools.perf;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;

/**
 * The command line of the benchmarks' history, one command per step.
 * <ul>
 * <li>{@code code <class folder> <output file>}: writes the fingerprint of every compiled benchmark, one per line: qualified method, tab, fingerprint.</li>
 * </ul>
 * Exit codes: 0 when the command did its work, 2 on wrong arguments or unreadable input; nothing is written then.
 */
public final class PerformanceHistoryMain {
    /** The command did its work. */
    static final int OK = 0;
    /** Wrong arguments or unreadable input. */
    static final int BAD_INPUT = 2;

    static final String USAGE = "usage: PerformanceHistoryMain code <class folder> <output file>";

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
}
