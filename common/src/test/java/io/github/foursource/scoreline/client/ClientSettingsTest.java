package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonParser;

public class ClientSettingsTest {
    @TempDir
    Path dir;

    /** Every warning the settings gave, in order. */
    private final List<String> warnings = new ArrayList<>();

    private Path file() {
        return dir.resolve(ClientSettings.FILE_NAME);
    }

    /** Loads the settings from {@link #dir}, with no modpack defaults. */
    private ClientSettings load() {
        return ClientSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
    }

    /**
     * Bug: a default other than the spec's (labeled), or the default not written to a new file
     */
    @Test
    void t373_defaultWithoutFile() throws IOException {
        ClientSettings settings = load();

        String inFile = JsonParser.parseString(Files.readString(file())).getAsJsonObject().get("timeFormat").getAsString();
        assertAll(() -> assertEquals(TimeFormat.LABELED, settings.get(ClientSettings.TIME_FORMAT), "TIME_FORMAT"), () -> assertEquals("labeled", inFile, "timeFormat in the file"),
                () -> assertEquals(List.of(), warnings, "warnings"));
    }

    /**
     * Bug: set not writing the file, so the change is gone after a restart
     */
    @Test
    void t398_setSavesAtOnce() {
        load().set(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL);

        assertEquals(TimeFormat.DECIMAL, load().get(ClientSettings.TIME_FORMAT));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: a change kept although the file could not be written, so the screen shows a value that is gone after a restart
     */
    @Test
    void t398_failedSaveKeepsOldValue() throws IOException {
        // A folder where the file belongs: it cannot be read or written
        Files.createDirectories(file());
        ClientSettings settings = load();
        warnings.clear();

        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL);

        assertEquals(TimeFormat.LABELED, settings.get(ClientSettings.TIME_FORMAT));
        assertEquals(1, warnings.size(), "expected the store's warning naming the file, got " + warnings);
    }

    /**
     * Bug: an unchanged value written on every screen save
     */
    @Test
    void t398_unchangedValueSavesNothing() throws IOException {
        // A folder where the file belongs: any save would fail with a warning
        Files.createDirectories(file());
        ClientSettings settings = load();
        warnings.clear();

        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.LABELED);

        assertEquals(List.of(), warnings);
    }
}
