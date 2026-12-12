package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.PoolEntry;
import java.lang.classfile.constantpool.StringEntry;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

public class LanguageFilesTest {
    /** The language every key is defined in; the game falls back to it for a key another language lacks. */
    private static final String ENGLISH = "en_us";
    /** What a whole translation key of the mod looks like in the code; {@code "scoreline.setting."}, the start of one, does not match. */
    private static final Pattern KEY = Pattern.compile("scoreline(\\.\\w+)+");
    /** Constants that look like a key and are none: the names of the loggers. */
    private static final Set<String> NOT_KEYS = Set.of("scoreline.net", "scoreline.net.payload");

    /**
     * Every language the mod has a file for, found in the folder, so a new language is checked without a change here.
     *
     * @return the files' names without {@code .json}, sorted
     */
    private static List<String> languages() throws IOException, URISyntaxException {
        Path folder = Path.of(LanguageFilesTest.class.getResource("/assets/scoreline/lang/" + ENGLISH + ".json").toURI()).getParent();
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(".json")).map(name -> name.substring(0, name.length() - ".json".length())).sorted().toList();
        }
    }

    /**
     * Every string constant in the main code's compiled classes. Read from the classes rather than the sources, so a key that only a comment mentions does not count as used.
     *
     * @return the constants' values
     */
    private static Set<String> stringConstants() throws IOException, URISyntaxException {
        Path classes = Path.of(Setting.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Set<String> constants = new HashSet<>();
        try (Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                for (PoolEntry entry : ClassFile.of().parse(file).constantPool()) {
                    if (entry instanceof StringEntry string) {
                        constants.add(string.stringValue());
                    }
                }
            }
        }
        return constants;
    }

    /**
     * Bug: a key renamed or removed in English but left in a translation, or misspelled there, so its text is never shown. A missing translation is no error here: the game shows the English text, and
     * the build warns about it
     */
    @Test
    void t569_translationsHaveOnlyEnglishKeys() throws IOException, URISyntaxException {
        Set<String> english = SettingTextsTest.readLanguage(ENGLISH).keySet();
        List<String> languages = languages();
        List<String> unknown = new ArrayList<>();
        for (String language : languages) {
            SettingTextsTest.readLanguage(language).keySet().stream().filter(key -> !english.contains(key)).forEach(key -> unknown.add(language + ": " + key));
        }

        assertAll(() -> assertTrue(languages.contains("de_de"), "the folder's languages are found: " + languages), () -> assertEquals(List.of(), unknown, "keys en_us.json lacks"));
    }

    /**
     * Bug: a text kept after the code that showed it is gone, which translators then translate for nothing
     */
    @Test
    void t570_everyEnglishKeyIsUsed() throws IOException, URISyntaxException {
        // A key stands in the code as a whole, except the settings' keys, which are put together from the setting's own key
        Set<String> used = stringConstants();
        used.addAll(SettingTextsTest.keysOf(ClientSettings.ALL));
        used.addAll(SettingTextsTest.keysOf(ServerSettings.ALL));

        List<String> unused = SettingTextsTest.readLanguage(ENGLISH).keySet().stream().filter(key -> !used.contains(key)).toList();

        assertEquals(List.of(), unused, "keys in en_us.json that no code uses");
    }

    /**
     * Bug: a text used in the code but not written in English, so every player sees the raw key
     */
    @Test
    void t571_everyKeyInTheCodeHasAnEnglishText() throws IOException, URISyntaxException {
        Set<String> english = SettingTextsTest.readLanguage(ENGLISH).keySet();

        List<String> missing = stringConstants().stream().filter(constant -> KEY.matcher(constant).matches() && !NOT_KEYS.contains(constant) && !english.contains(constant)).sorted().toList();

        assertEquals(List.of(), missing, "keys in the code that en_us.json lacks");
    }
}
