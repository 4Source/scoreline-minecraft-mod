package io.github.foursource.scoreline.tools.release;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Starts {@link DocsVersions} on files and exits: reads {@code mike list --json}'s output and writes the mike commands of the release's docs deploy into a file, one command per line, its arguments
 * separated by tabs (a title has spaces). A file, because Gradle's own lines share standard output. It holds nothing else, so the coverage gate of {@code tools} can leave it out.
 * {@code ./gradlew :tools:docsVersions --args="..."} starts it in the repository root.
 */
public final class DocsVersionsLauncher {
    private DocsVersionsLauncher() {}

    /**
     * @param args the file with {@code mike list --json}'s output, the release version, {@code changed} or {@code unchanged}, the output file
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 4 || !List.of("changed", "unchanged").contains(args[2])) {
            System.err.println("Usage: <mike list --json file> <release version> changed|unchanged <output file>");
            System.exit(2);
        }
        List<List<String>> commands;
        try {
            commands = DocsVersions.deployCommands(Files.readString(Path.of(args[0])), args[1], args[2].equals("changed"));
        }
        catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
            return;
        }
        StringBuilder lines = new StringBuilder();
        commands.forEach(command -> lines.append(String.join("\t", command)).append('\n'));
        Files.writeString(Path.of(args[3]), lines);
        System.out.print(lines);
    }
}
