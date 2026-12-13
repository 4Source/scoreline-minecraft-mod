package io.github.foursource.scoreline.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonParser;

import io.github.foursource.scoreline.settings.Setting;

public class ServerSettingsTest {
    @TempDir
    Path dir;

    /** Every warning the settings gave, in order. */
    private final List<String> warnings = new ArrayList<>();

    /** What the listeners saw, in the order they ran. */
    private final List<String> runs = new ArrayList<>();

    private Path file() {
        return dir.resolve(ServerSettings.FILE_NAME);
    }

    /** Loads the settings from {@link #dir}, with no modpack defaults. */
    private ServerSettings load() {
        return ServerSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
    }

    /** The refresh interval the file on disk holds. */
    private int intervalInFile() throws IOException {
        return JsonParser.parseString(Files.readString(file())).getAsJsonObject().get(ServerSettings.REFRESH_INTERVAL.key()).getAsInt();
    }

    /**
     * Bug: an out-of-range value from a modified screen reaching the hello unclamped
     */
    @Test
    void t368_changeIsNormalized() throws IOException {
        Files.writeString(file(), "{\"refreshIntervalMillis\": 5000}");
        ServerSettings settings = load();
        settings.addListener(() -> runs.add("listener"), ServerSettings.REFRESH_INTERVAL);

        settings.set(ServerSettings.REFRESH_INTERVAL, 0);
        assertEquals(50, settings.get(ServerSettings.REFRESH_INTERVAL));
        assertEquals(50, intervalInFile());
        assertEquals(List.of("listener"), runs);

        // The stored value is already 50, so nothing changed
        settings.set(ServerSettings.REFRESH_INTERVAL, 50);
        assertEquals(List.of("listener"), runs);

        // Between two steps: the nearest one below
        settings.set(ServerSettings.REFRESH_INTERVAL, 1074);
        assertEquals(1050, settings.get(ServerSettings.REFRESH_INTERVAL));
    }

    /**
     * Bug: a change applied although the file could not be written, so it seems to work and is gone after a restart, or kept without its listeners, so the screen and later joins show a value the gate
     * and the players online never got
     */
    @Test
    void t392_failedSaveKeepsOldValue() throws IOException {
        // A folder where the file belongs: it cannot be read or written
        Files.createDirectories(file());
        ServerSettings settings = load();
        warnings.clear();
        settings.addListener(() -> runs.add("listener"), ServerSettings.REFRESH_INTERVAL);

        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);

        assertEquals(List.of(), runs);
        assertEquals(ServerSettings.REFRESH_INTERVAL.defaultValue(), settings.get(ServerSettings.REFRESH_INTERVAL));
        assertEquals(1, warnings.size(), "expected the store's warning naming the file, got " + warnings);
    }

    /**
     * Bug: listeners run before the save, so a hello announces a value a crash would lose
     */
    @Test
    void t369_listenersRunInOrderAfterSave() {
        ServerSettings settings = load();
        settings.addListener(() -> {
            try {
                runs.add("first sees " + intervalInFile());
            }
            catch (IOException e) {
                throw new AssertionError("file not readable in the listener", e);
            }
        }, ServerSettings.REFRESH_INTERVAL);
        settings.addListener(() -> runs.add("second"), ServerSettings.REFRESH_INTERVAL);

        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);

        assertEquals(List.of("first sees 5000", "second"), runs);
    }

    /**
     * Bug: a listener run for a setting it does not listen to, run twice when added twice, or the list form registering only its first setting
     */
    @Test
    void t424_listenersRunOnlyForTheirSettings() {
        ServerSettings settings = load();
        Runnable interval = () -> runs.add("interval");
        settings.addListener(interval, ServerSettings.REFRESH_INTERVAL);
        settings.addListener(interval, ServerSettings.REFRESH_INTERVAL);
        settings.addListener(() -> runs.add("both"), List.of(ServerSettings.REFRESH_INTERVAL, ServerSettings.BUDGET_CAPACITY));

        settings.set(ServerSettings.BUDGET_CAPACITY, 3);
        assertEquals(List.of("both"), runs);

        settings.set(ServerSettings.REFRESH_INTERVAL, 5000);
        assertEquals(List.of("both", "interval", "both"), runs);
    }

    /**
     * Bug: a change of a setting without listeners failing instead of being saved
     */
    @Test
    void t424_changeWithoutListenersIsSaved() throws IOException {
        ServerSettings settings = load();

        settings.set(ServerSettings.BUDGET_CAPACITY, 3);

        assertEquals(3, settings.get(ServerSettings.BUDGET_CAPACITY));
        assertEquals(3, JsonParser.parseString(Files.readString(file())).getAsJsonObject().get(ServerSettings.BUDGET_CAPACITY.key()).getAsInt());
    }

    /**
     * Bug: the server's warnings not passed on, or without their prefix, so a host's log does not tell them apart from the client's
     */
    @Test
    void t425_warningsCarryTheServerPrefix() throws IOException {
        Files.writeString(file(), "not json");

        load();

        assertFalse(warnings.isEmpty(), "expected a warning for the unreadable file");
        assertTrue(warnings.stream().allMatch(warning -> warning.startsWith("Server: ")), "expected every warning to start with \"Server: \", got " + warnings);
    }

    /**
     * Bug: a hello sent twice for one Save; listeners after a refused change
     */
    @Test
    void t563_setOfAMapRunsEachListenerOnce() throws IOException {
        ServerSettings settings = load();
        settings.addListener(() -> runs.add("both"), List.of(ServerSettings.REFRESH_INTERVAL, ServerSettings.BUDGET_CAPACITY));
        settings.addListener(() -> runs.add("budget"), ServerSettings.BUDGET_CAPACITY);
        Map<Setting<?>, Object> changes = new LinkedHashMap<>();
        changes.put(ServerSettings.REFRESH_INTERVAL, 2000);
        changes.put(ServerSettings.BUDGET_CAPACITY, 7);

        settings.set(changes);

        assertEquals(List.of("both", "budget"), runs, "each listener once, in the order added");

        runs.clear();
        settings.set(changes);

        assertEquals(List.of(), runs, "the same values again");

        // A folder that is not empty takes the file's place, so the next save fails
        Files.delete(file());
        Files.createDirectories(file().resolve("blocker"));
        Map<Setting<?>, Object> failing = new LinkedHashMap<>();
        failing.put(ServerSettings.REFRESH_INTERVAL, 3000);
        failing.put(ServerSettings.BUDGET_CAPACITY, 9);

        settings.set(failing);

        assertEquals(List.of(), runs, "after a failed save");
        assertEquals(2000, settings.get(ServerSettings.REFRESH_INTERVAL), "interval kept");
        assertEquals(7, settings.get(ServerSettings.BUDGET_CAPACITY), "budget kept");
    }
}
