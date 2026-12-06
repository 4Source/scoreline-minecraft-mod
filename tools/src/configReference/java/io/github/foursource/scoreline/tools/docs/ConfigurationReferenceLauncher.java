package io.github.foursource.scoreline.tools.docs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonParser;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.SettingList;

/**
 * Starts {@link ConfigurationReference} on the two configuration pages and exits: fills their generated blocks with the English texts and writes back each page that changed. The problems of both
 * pages are reported together, and no page is written while either has one. It holds nothing else, so the coverage gate of {@code tools} can leave it out.
 * {@code ./gradlew :tools:generateConfigReference} starts it in the repository root.
 */
public final class ConfigurationReferenceLauncher {
    private ConfigurationReferenceLauncher() {}

    /**
     * @param args the client page, the server page, the English language file
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("Usage: <client page> <server page> <en_us.json>");
            System.exit(2);
        }
        Map<String, String> texts = new HashMap<>();
        JsonParser.parseString(Files.readString(Path.of(args[2]))).getAsJsonObject().entrySet().forEach(entry -> texts.put(entry.getKey(), entry.getValue().getAsString()));

        Path[] files = { Path.of(args[0]), Path.of(args[1]) };
        SettingList[] settings = { ClientSettings.ALL, ServerSettings.ALL };
        String[] current = new String[2];
        String[] updated = new String[2];
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            current[i] = Files.readString(files[i]);
            try {
                updated[i] = ConfigurationReference.update(current[i], settings[i], texts::get);
            }
            catch (IllegalArgumentException e) {
                problems.add(files[i] + ":\n" + e.getMessage());
            }
        }
        if (!problems.isEmpty()) {
            System.err.println(String.join("\n", problems));
            System.exit(1);
            return;
        }
        for (int i = 0; i < 2; i++) {
            if (updated[i].equals(current[i])) {
                System.out.println(files[i] + " is up to date");
            }
            else {
                Files.writeString(files[i], updated[i]);
                System.out.println(files[i] + " updated");
            }
        }
    }
}
