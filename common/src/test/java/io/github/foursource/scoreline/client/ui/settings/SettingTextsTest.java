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

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

    private static JsonObject readLanguage(String language) throws IOException {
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

    /** Every translation key a setting's definition uses: name, description, unit, each choice. */
    private static List<String> keysOf(SettingList settings) {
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
     * Bug: a setting added without its texts, so the screen shows the raw key
     */
    @ParameterizedTest
    @ValueSource(strings = { "en_us", "de_de" })
    void t389_everySettingAndTabHasItsTexts(String language) throws IOException {
        JsonObject texts = readLanguage(language);
        List<String> keys = new ArrayList<>();
        keys.addAll(keysOf(ClientSettings.ALL));
        keys.addAll(keysOf(ServerSettings.ALL));
        keys.addAll(SCREEN_KEYS);
        // The tabs as a host sees them, which is every tab
        List<String> warnings = new ArrayList<>();
        ClientSettings client = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
        ServerSettings server = ServerSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
        SettingsScreenContent.of(client, Optional.of(new FakeHostedServer(server))).categories().forEach(category -> keys.add(category.nameKey()));

        List<String> missing = keys.stream().filter(key -> !texts.has(key)).toList();

        assertEquals(List.of(), missing, language + ".json lacks these keys");
    }
}
