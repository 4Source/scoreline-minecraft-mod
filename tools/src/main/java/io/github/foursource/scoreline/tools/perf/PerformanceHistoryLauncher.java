package io.github.foursource.scoreline.tools.perf;

/**
 * Starts {@link PerformanceHistoryMain} and exits the process with its result. It holds nothing else, so the coverage gate of {@code tools} can leave it out: {@code System.exit} cannot run in a unit
 * test.
 */
public final class PerformanceHistoryLauncher {
    private PerformanceHistoryLauncher() {}

    /**
     * @param args see {@link PerformanceHistoryMain}
     */
    public static void main(String[] args) {
        System.exit(PerformanceHistoryMain.run(args, System.out, System.err));
    }
}
