package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import io.github.foursource.scoreline.settings.SettingList;

public class SettingTextsTest {
    /** The screen's own texts, set in SettingsScreen and UnsavedChangesScreen, which no unit test reaches. */
    private static final List<String> SCREEN_KEYS = List.of("scoreline.settings.title", "scoreline.settings.search", "scoreline.settings.save", "scoreline.settings.default",
            "scoreline.settings.since", "scoreline.settings.tabWithHits", "scoreline.settings.saveWithCount", "scoreline.settings.key", "scoreline.settings.changed", "scoreline.settings.noMatches",
            "scoreline.settings.unsaved.title", "scoreline.settings.unsaved.message", "scoreline.settings.discard", "scoreline.settings.keepEditing", "scoreline.settings.example",
            "scoreline.settings.clear", "scoreline.settings.docs", "scoreline.settings.reset");

    @TempDir
    Path dir;

    /**
     * Reads one of the mod's language files.
     *
     * @param language the file's name without {@code .json}, for example {@code en_us}
     * @return its keys and texts
     */
    static JsonObject readLanguage(String language) throws IOException {
        String path = "/assets/scoreline/lang/" + language + ".json";
        try (InputStream in = SettingTextsTest.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("missing on the test classpath: " + path);
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }

    /**
     * Every translation key the settings' definitions use: name, description, unit, each choice.
     *
     * @param settings the settings of one file
     * @return the keys, setting by setting
     */
    static List<String> keysOf(SettingList settings) {
        List<String> keys = new ArrayList<>();
        for (Setting<?> setting : settings.settings()) {
            keys.add(setting.nameKey());
            keys.add(setting.descriptionKey());
            if (setting instanceof IntegerSetting integer && integer.unitKey() != null) {
                keys.add(integer.unitKey());
            }
            if (setting instanceof EnumSetting<?> choices) {
                keys.addAll(choiceKeys(choices));
            }
        }
        return keys;
    }

    private static <E extends Enum<E>> List<String> choiceKeys(EnumSetting<E> setting) {
        return List.of(setting.type().getEnumConstants()).stream().map(setting::valueKey).toList();
    }

    /**
     * Bug: a setting added without its texts, so the screen shows the raw key. English only: in another language the game shows the English text for a missing one, and the build warns about it
     */
    @Test
    void t389_everySettingAndTabHasItsTexts() throws IOException {
        JsonObject texts = readLanguage("en_us");
        List<String> keys = new ArrayList<>();
        keys.addAll(keysOf(ClientSettings.ALL));
        keys.addAll(keysOf(ServerSettings.ALL));
        keys.addAll(SCREEN_KEYS);
        // The tabs as a host sees them, which is every tab
        List<String> warnings = new ArrayList<>();
        ClientSettings client = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
        ServerSettings server = ServerSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
        SettingsCategory.all(client, Optional.of(new FakeHostedServer(server))).forEach(category -> keys.add(category.nameKey()));

        List<String> missing = keys.stream().filter(key -> !texts.has(key)).toList();

        assertEquals(List.of(), missing, "en_us.json lacks these keys");
    }
}
