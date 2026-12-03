package io.github.foursource.scoreline.settings;

import static io.github.foursource.scoreline.settings.SettingFixtures.B;
import static io.github.foursource.scoreline.settings.SettingFixtures.E;
import static io.github.foursource.scoreline.settings.SettingFixtures.I;
import static io.github.foursource.scoreline.settings.SettingFixtures.S;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import io.github.foursource.scoreline.settings.SettingFixtures.TestMode;

public class SettingStoreTest {
    private static final String FILE_NAME = "x.json";

    @TempDir
    Path dir;

    /** Every warning the store gave, in order. */
    private final List<String> warnings = new ArrayList<>();

    /** The modpack's defaults file; missing unless a test writes it. */
    private Path defaultsFile() {
        return dir.resolve("defaultconfigs").resolve(FILE_NAME);
    }

    /** Writes {@code json} as the modpack's defaults file. */
    private void writeDefaults(String json) throws IOException {
        Files.createDirectories(defaultsFile().getParent());
        Files.writeString(defaultsFile(), json);
    }

    private Path file() {
        return dir.resolve(FILE_NAME);
    }

    /** A list of the given settings, in the given order. */
    private static SettingList list(Setting<?>... settings) {
        SettingList.Builder builder = SettingList.builder();
        for (Setting<?> setting : settings) {
            builder.add(setting);
        }
        return builder.build();
    }

    /** Writes {@code json} as the file, then loads it with the given settings. */
    private SettingStore load(String json, Setting<?>... settings) throws IOException {
        Files.writeString(file(), json);
        return SettingStore.load(file(), defaultsFile(), list(settings), warnings::add);
    }

    /** The file of the setting's key with one raw JSON value, for example {@code {"interval": 2.5}}. */
    private static String entry(Setting<?> setting, String rawValue) {
        return "{\"" + setting.key() + "\": " + rawValue + "}";
    }

    private JsonObject readFile(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    /**
     * Bug: a missing file not written, or written with other values than the defaults
     */
    @Test
    void t351_missingFileWrittenWithDefaults() throws IOException {
        // Neither the file nor its folder exist
        Path missing = dir.resolve("config").resolve(FILE_NAME);

        SettingStore store = SettingStore.load(missing, defaultsFile(), list(B, I), warnings::add);

        assertTrue(store.get(B));
        assertEquals(2, store.get(I));
        assertEquals(JsonParser.parseString("{\"flag\": true, \"interval\": 2}"), readFile(missing));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: values read but the defaults returned
     */
    @Test
    void t352_valuesRead() throws IOException {
        SettingStore store = load("{\"flag\": false, \"interval\": 7}", B, I);

        assertFalse(store.get(B));
        assertEquals(7, store.get(I));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: an off-by-one at either bound, or a clamp that warns for allowed values
     */
    @ParameterizedTest(name = "{0} → {1}, {2} warning(s)")
    @CsvSource({ "0, 1, 1", "1, 1, 0", "60, 60, 0", "61, 60, 1" })
    void t353_valuesClampedAtBounds(String rawValue, int expected, int warningCount) throws IOException {
        SettingStore store = load(entry(I, rawValue), I);

        assertEquals(expected, store.get(I));
        assertEquals(warningCount, warnings.size());
    }

    /**
     * Bug: a huge number wrapping through {@code int} to an allowed or negative value
     */
    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({ "1e30, 60", "-1e30, 1" })
    void t354_hugeNumbersClamped(String rawValue, int expected) throws IOException {
        SettingStore store = load(entry(I, rawValue), I);

        assertEquals(expected, store.get(I));
        assertEquals(1, warnings.size());
    }

    static Stream<Arguments> wrongTypes() {
        return Stream.of(Arguments.of(I, "2.5"), Arguments.of(I, "\"7\""), Arguments.of(I, "true"), Arguments.of(I, "null"), Arguments.of(I, "NaN"), Arguments.of(I, "Infinity"),
                Arguments.of(B, "\"true\""), Arguments.of(B, "1"), Arguments.of(B, "null"), Arguments.of(new BooleanSetting("off", false, "v0.4"), "\"true\""));
    }

    /**
     * Bug: {@code getAsInt} truncating {@code 2.5}, Gson's lenient string-to-number read, or {@code NaN} throwing out of {@code load}, or a wrong type read as {@code true}
     */
    @ParameterizedTest(name = "{0} with {1}")
    @MethodSource("wrongTypes")
    void t355_wrongTypeGivesDefault(Setting<?> setting, String rawValue) throws IOException {
        SettingStore store = load(entry(setting, rawValue), setting);

        assertEquals(setting.defaultValue(), store.get(setting));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains(setting.key()), "the warning names the key: " + warnings.getFirst());
    }

    /**
     * Bug: a whole number written with a fraction ({@code 2.0}) treated as the wrong type
     */
    @Test
    void t355_wholeFractionReadAsInt() throws IOException {
        SettingStore store = load(entry(I, "2.0"), I);

        assertEquals(2, store.get(I));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: a missing key warned about, or {@code load} rewriting the file
     */
    @Test
    void t356_missingKeyKeepsDefaultSilently() throws IOException {
        String json = "{\"interval\": 5}";

        SettingStore store = load(json, B, I);

        assertTrue(store.get(B));
        assertEquals(List.of(), warnings);
        assertEquals(json, Files.readString(file()));
    }

    /**
     * Bug: a malformed file overwritten with defaults, at load or at the first change, or its warning naming the defaults file
     */
    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = { "{", "[]", "\"text\"", "" })
    void t357_unreadableFileKeptAndNeverWritten(String json) throws IOException {
        SettingStore store = load(json, B, I);
        byte[] bytes = Files.readAllBytes(file());

        assertTrue(store.get(B));
        assertEquals(2, store.get(I));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().startsWith(file().toString()), "the warning names the file: " + warnings.getFirst());

        store.set(I, 9);

        assertFalse(store.save());
        assertEquals(2, warnings.size());
        assertArrayEquals(bytes, Files.readAllBytes(file()));
    }

    /**
     * Bug: an I/O error while reading escaping {@code load}, or its warning naming the defaults file
     */
    @Test
    void t357_folderInPlaceOfFile() throws IOException {
        Files.createDirectories(file());

        SettingStore store = SettingStore.load(file(), defaultsFile(), list(B, I), warnings::add);

        assertTrue(store.get(B));
        assertEquals(2, store.get(I));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().startsWith(file().toString()), "the warning names the file: " + warnings.getFirst());
    }

    /**
     * Bug: unknown keys dropped on save
     */
    @Test
    void t358_unknownKeysKept() throws IOException {
        SettingStore store = load("{\"interval\": 9, \"future\": {\"a\": 1}, \"flag\": false}", B, I);

        store.set(I, 10);

        assertTrue(store.save());
        JsonObject saved = readFile(file());
        // The known settings in definition order, then the unknown keys
        assertEquals(List.of("flag", "interval", "future"), List.copyOf(saved.keySet()));
        assertEquals(new JsonPrimitive(false), saved.get("flag"));
        assertEquals(new JsonPrimitive(10), saved.get("interval"));
        assertEquals(JsonParser.parseString("{\"a\": 1}"), saved.get("future"));
    }

    /**
     * Bug: {@code set} storing the raw value, or reporting a change that did not happen
     */
    @Test
    void t359_setNormalizesAndReportsChange() throws IOException {
        SettingStore store = load("{}", I);

        assertTrue(store.set(I, 99));
        assertEquals(60, store.get(I));

        assertFalse(store.set(I, 60));
    }

    /**
     * Bug: {@code set} writing the file, so the screen's setters each write once
     */
    @Test
    void t360_setDoesNotWrite() throws IOException {
        SettingStore store = SettingStore.load(file(), defaultsFile(), list(B), warnings::add);

        store.set(B, false);
        assertFalse(store.get(B));
        store.set(B, true);
        assertTrue(store.get(B));
        store.set(B, false);

        assertTrue(SettingStore.load(file(), defaultsFile(), list(B), warnings::add).get(B));
    }

    /**
     * Bug: an exception escaping {@code save}, or the value reverted
     */
    @Test
    void t361_failedSaveKeepsValue() throws IOException {
        // Loaded from a missing file, which is written without a warning
        SettingStore store = SettingStore.load(file(), defaultsFile(), list(B, I), warnings::add);
        // A folder that is not empty takes the file's place, so no move can replace it
        Files.delete(file());
        Files.createDirectories(file().resolve("blocker"));

        store.set(I, 9);

        assertFalse(store.save());
        assertEquals(1, warnings.size());
        assertEquals(9, store.get(I));
    }

    /**
     * Bug: an unknown setting read as {@code null}, or stored by {@code set} beside the file's settings
     */
    @Test
    void t362_unknownSettingThrows() throws IOException {
        SettingStore store = load("{}", B, I);

        IntegerSetting other = new IntegerSetting("other", 1, 1, 60, 1, "scoreline.unit.seconds", "v0.4");

        assertThrows(IllegalArgumentException.class, () -> store.get(other));
        assertThrows(IllegalArgumentException.class, () -> store.set(other, 1));
    }

    /**
     * Bug: a huge exponent expanded into a {@code BigInteger}, hanging the start
     */
    @Test
    @Timeout(5)
    void t390_hugeExponentReadQuickly() throws IOException {
        SettingStore store = load(entry(I, "1e999999999"), I);

        assertEquals(60, store.get(I));
        assertEquals(1, warnings.size());
    }

    /**
     * Bug: a duplicate key read as the first, unlike Gson and the admin's last edit
     */
    @Test
    void t391_lastDuplicateKeyWins() throws IOException {
        SettingStore store = load("{\"interval\": 3, \"interval\": 8}", I);

        assertEquals(8, store.get(I));
    }

    /**
     * Bug: values between steps kept, so the slider shows a value it cannot reach, or rounding toward zero instead of to the nearest
     */
    @Test
    void t393_valuesMovedToNearestStep() throws IOException {
        SettingStore store = load("{}", S);

        store.set(S, 12);
        assertEquals(10, store.get(S));
        store.set(S, 13);
        assertEquals(15, store.get(S));

        assertFileValue("7", 5, 1);
        assertFileValue("8", 10, 1);
        assertFileValue("100", 100, 0);
        assertFileValue("-3", 0, 1);
    }

    /** Loads {@code S} from a file with {@code rawValue} and checks the value and how many warnings that load gave. */
    private void assertFileValue(String rawValue, int expected, int warningCount) throws IOException {
        warnings.clear();

        SettingStore store = load(entry(S, rawValue), S);

        assertEquals(expected, store.get(S), "file value " + rawValue);
        assertEquals(warningCount, warnings.size(), "warnings for file value " + rawValue);
    }

    /**
     * Bug: constants written with {@code name()} in upper case, or an unknown value from a newer version throwing {@code IllegalArgumentException} from {@code valueOf}
     */
    @Test
    void t394_enumReadAndWrittenInLowerCase() throws IOException {
        assertEquals(TestMode.SECOND_ONE, load(entry(E, "\"second_one\""), E).get(E));
        assertEquals(List.of(), warnings);

        // Another case, a value of a newer version, and a number
        for (String rawValue : List.of("\"SECOND_ONE\"", "\"third\"", "2", "null")) {
            warnings.clear();

            assertEquals(TestMode.FIRST, load(entry(E, rawValue), E).get(E), "file value " + rawValue);
            assertEquals(1, warnings.size(), "warnings for file value " + rawValue);
            assertTrue(warnings.getFirst().contains("'first', 'second_one'"), "the warning lists the allowed values: " + warnings.getFirst());
        }

        assertEquals(new JsonPrimitive("second_one"), E.write(TestMode.SECOND_ONE));

        SettingStore store = load("{}", E);
        assertTrue(store.set(E, TestMode.SECOND_ONE));
        assertEquals(TestMode.SECOND_ONE, store.get(E));
    }

    /**
     * Bug: the modpack's defaults ignored, or applied only when the whole file is missing
     */
    @Test
    void t413_defaultsFileFillsMissingKeys() throws IOException {
        writeDefaults("{\"interval\": 7}");

        SettingStore store = load("{\"flag\": false}", B, I);

        assertEquals(7, store.get(I));
        assertFalse(store.get(B));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: the modpack's defaults overriding the player's own value
     */
    @Test
    void t414_configFileWinsOverDefaultsFile() throws IOException {
        writeDefaults("{\"interval\": 7}");

        SettingStore store = load("{\"interval\": 9}", I);

        assertEquals(9, store.get(I));
    }

    /**
     * Bug: a new config file written with the mod's defaults instead of the modpack's
     */
    @Test
    void t415_missingFileWrittenFromDefaultsFile() throws IOException {
        writeDefaults("{\"interval\": 7, \"flag\": false}");

        SettingStore.load(file(), defaultsFile(), list(B, I), warnings::add);

        assertEquals(JsonParser.parseString("{\"flag\": false, \"interval\": 7}"), readFile(file()));
    }

    /**
     * Bug: an out-of-range value from the modpack used unchecked
     */
    @Test
    void t416_defaultsFileValueCorrected() throws IOException {
        writeDefaults("{\"interval\": 99}");

        SettingStore store = load("{}", I);

        assertEquals(60, store.get(I));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains("defaultconfigs"), "the warning names the defaults file: " + warnings.getFirst());
    }

    /**
     * Bug: an unreadable defaults file stopping the start, or marking the config file unreadable
     */
    @Test
    void t417_unreadableDefaultsFileSkipped() throws IOException {
        writeDefaults("{");

        SettingStore store = load("{}", I);

        assertEquals(2, store.get(I));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains("defaultconfigs"), "the warning names the defaults file: " + warnings.getFirst());
        assertTrue(store.save());
    }

    /**
     * Bug: the modpack's file written, or its unknown keys copied into the player's file
     */
    @Test
    void t418_defaultsFileNeverWritten() throws IOException {
        writeDefaults("{\"interval\": 7, \"other\": 1}");
        byte[] bytes = Files.readAllBytes(defaultsFile());
        SettingStore store = load("{}", I);

        store.set(I, 9);

        assertTrue(store.save());
        assertArrayEquals(bytes, Files.readAllBytes(defaultsFile()));
        assertFalse(readFile(file()).has("other"));
    }
}
