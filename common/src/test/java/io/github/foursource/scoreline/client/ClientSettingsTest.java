package io.github.foursource.scoreline.client;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonParser;

public class ClientSettingsTest {
    /** Play time, the first column's default. */
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";
    /** Deaths, the second column's default. */
    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    /** A stat no default column shows. */
    private static final String JUMPS = "minecraft.custom:minecraft.jump";
    /** Another stat no default column shows. */
    private static final String DROPS = "minecraft.custom:minecraft.drop";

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
     * Bug: an upgrade from v0.4 losing the two columns players had
     */
    @Test
    void t478_fileWithoutV05KeysGetsDefaults() throws IOException {
        // A file as v0.4 wrote it: the time format only
        Files.writeString(file(), "{\"timeFormat\": \"decimal\"}");

        ClientSettings settings = load();

        assertAll(() -> assertEquals(List.of(PLAY_TIME, DEATHS, "", "", "", ""), settings.get(ClientSettings.STAT_COLUMNS), "STAT_COLUMNS"),
                () -> assertEquals(ColumnHeaderStyle.ICON_NAME_AND_TYPE, settings.get(ClientSettings.HEADER_STYLE), "HEADER_STYLE"),
                () -> assertEquals(TimeFormat.DECIMAL, settings.get(ClientSettings.TIME_FORMAT), "TIME_FORMAT kept"));
    }

    /**
     * Bug: a new setting missing from the file and the General tab, or the columns before the short settings
     */
    @Test
    void t479_allInFileOrder() {
        assertEquals(List.of(ClientSettings.TIME_FORMAT, ClientSettings.HEADER_STYLE, ClientSettings.STAT_COLUMNS), ClientSettings.ALL.settings());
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

    /**
     * Bug: an empty column requested; a duplicate a caller set requested twice
     */
    @Test
    void t480_emptiesLeftOutDuplicatesOnce() {
        ClientSettings settings = load();
        settings.set(ClientSettings.STAT_COLUMNS, List.of(DEATHS, "", PLAY_TIME, "", "", ""));

        assertEquals(List.of(DEATHS, PLAY_TIME), settings.statColumnIds(), "empty columns");

        settings.set(ClientSettings.STAT_COLUMNS, List.of(DEATHS, "", PLAY_TIME, JUMPS, JUMPS, ""));

        assertEquals(List.of(DEATHS, "", PLAY_TIME, JUMPS, "", ""), settings.get(ClientSettings.STAT_COLUMNS), "jump in entries 3 and 4");
        assertEquals(List.of(DEATHS, PLAY_TIME, JUMPS), settings.statColumnIds(), "jump in entries 3 and 4");
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: a list rebuilt per tick (allocation), a change not seen until restart (also when it comes as a map, as Save sends it), or a list showing a change the file refused
     */
    @Test
    void t481_sameListUntilAColumnChanges() throws IOException {
        ClientSettings settings = load();
        List<String> ids = settings.statColumnIds();

        assertSame(ids, settings.statColumnIds(), "no change");

        settings.set(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL);
        assertSame(ids, settings.statColumnIds(), "after a change that is no column");

        settings.set(ClientSettings.STAT_COLUMNS, List.of(PLAY_TIME, DEATHS, JUMPS, "", "", ""));
        List<String> changed = settings.statColumnIds();
        assertNotSame(ids, changed, "after a column change");
        assertEquals(List.of(PLAY_TIME, DEATHS, JUMPS), changed);

        settings.set(Map.of(ClientSettings.STAT_COLUMNS, List.of(DEATHS, "", "", "", "", "")));
        assertEquals(List.of(DEATHS), settings.statColumnIds(), "after a map that saves");
        changed = settings.statColumnIds();

        // A folder that is not empty where the file belongs: the next save cannot move its file over it
        Files.delete(file());
        Files.createDirectories(file().resolve("blocker"));
        settings.set(Map.of(ClientSettings.STAT_COLUMNS, List.of(PLAY_TIME, DEATHS, JUMPS, DROPS, "", "")));

        assertSame(changed, settings.statColumnIds(), "after a failed save");
    }

    /**
     * Asserts that one of the warnings contains each given text.
     *
     * @param texts what one warning must name
     */
    private void assertAWarningNaming(String... texts) {
        assertTrue(warnings.stream().anyMatch(warning -> Arrays.stream(texts).allMatch(warning::contains)), "a warning naming " + Arrays.toString(texts) + ": " + warnings);
    }

    /**
     * Bug: a hand-edited duplicate shown as two columns; the later column kept instead of the first; the file still showing the duplicate the mod no longer uses
     */
    @Test
    void t561_duplicateColumnsClearedOnLoad() throws IOException {
        String text = """
                {
                  "statColumns": ["minecraft.custom:minecraft.deaths", "", "", "minecraft.custom:minecraft.deaths", "minecraft.custom:minecraft.jump", "minecraft.custom:minecraft.deaths"]
                }""";
        Files.writeString(file(), text);

        ClientSettings settings = load();

        assertAll(() -> assertEquals(List.of(DEATHS, "", "", "", JUMPS, ""), settings.get(ClientSettings.STAT_COLUMNS), "STAT_COLUMNS"),
                () -> assertEquals(List.of(DEATHS, JUMPS), settings.statColumnIds(), "statColumnIds"), () -> assertEquals(2, warnings.size(), "warnings: " + warnings),
                () -> assertAWarningNaming("statColumns", "entry 3", "entry 0"), () -> assertAWarningNaming("statColumns", "entry 5", "entry 0"),
                () -> assertEquals(ClientSettings.STAT_COLUMNS.write(List.of(DEATHS, "", "", "", JUMPS, "")), JsonParser.parseString(Files.readString(file())).getAsJsonObject().get("statColumns"),
                        "file on disk"));
    }
}
