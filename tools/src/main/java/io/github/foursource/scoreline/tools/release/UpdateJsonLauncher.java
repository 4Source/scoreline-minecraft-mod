package io.github.foursource.scoreline.tools.release;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Starts {@link UpdateJson} on files and exits: reads {@code update.json} (a missing file starts a new one), adds the release and writes the file back only when that worked. It holds nothing else, so
 * the coverage gate of {@code tools} can leave it out. {@code ./gradlew :tools:updateJson --args="..."} starts it in the repository root.
 */
public final class UpdateJsonLauncher {
    private UpdateJsonLauncher() {}

    /**
     * @param args the update.json file, the Minecraft version, the mod version, a file with the changelog text, the homepage
     */
    public static void main(String[] args) throws Exception {
        if (args.length != 5) {
            System.err.println("Usage: <update.json> <minecraft version> <mod version> <changelog file> <homepage>");
            System.exit(2);
        }
        Path file = Path.of(args[0]);
        String current = Files.exists(file) ? Files.readString(file) : "";
        String changelog = Files.readString(Path.of(args[3])).strip();
        String updated;
        try {
            updated = UpdateJson.update(current, args[1], args[2], changelog, args[4]);
        }
        catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
            return;
        }
        Files.writeString(file, updated + "\n");
        System.out.println(updated);
    }
}
