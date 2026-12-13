package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;

public class SettingsCategoryTest {
    private static final String GENERAL = "scoreline.settings.category.general";
    private static final String SERVER = "scoreline.settings.category.server";

    @TempDir
    Path dir;

    /** Every warning the settings gave, in order. */
    private final List<String> warnings = new ArrayList<>();

    private ClientSettings client;
    private ServerSettings server;

    @BeforeEach
    void loadSettings() {
        client = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
        server = ServerSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
    }

    /** The settings file of one side, as it is on disk. */
    private JsonObject file(String fileName) throws IOException {
        return JsonParser.parseString(Files.readString(dir.resolve(fileName))).getAsJsonObject();
    }

    /** The tabs' translation keys, in order. */
    private static List<String> nameKeys(List<SettingsCategory> categories) {
        return categories.stream().map(SettingsCategory::nameKey).toList();
    }

    /** The settings of a tab's entries, in order. */
    private static List<Setting<?>> settingsOf(SettingsCategory category) {
        return category.entries().stream().<Setting<?>>map(SettingEntry::setting).toList();
    }

    /** The entry of a setting in a tab; the very definition, not an equal one. */
    @SuppressWarnings("unchecked")
    private static <T> SettingEntry<T> entry(SettingsCategory category, Setting<T> setting) {
        return (SettingEntry<T>) category.entries().stream().filter(entry -> entry.setting() == setting).findFirst()
                .orElseThrow(() -> new AssertionError("no entry for " + setting.key() + " in " + category.nameKey()));
    }

    /** The tab with this translation key. */
    private static SettingsCategory category(List<SettingsCategory> categories, String nameKey) {
        return categories.stream().filter(category -> category.nameKey().equals(nameKey)).findFirst().orElseThrow(() -> new AssertionError("no tab " + nameKey));
    }

    /** Each server setting with a value other than its default. */
    static Stream<Arguments> serverChanges() {
        return Stream.of(Arguments.of(ServerSettings.REFRESH_INTERVAL, 2000), Arguments.of(ServerSettings.BUDGET_CAPACITY, 3));
    }

    /**
     * Bug: a server tab shown to a guest, or entries in another order than the spec's table
     */
    @Test
    void t380_withoutHostedServerOnlyGeneral() {
        List<SettingsCategory> categories = SettingsCategory.all(client, Optional.empty());

        assertEquals(List.of(GENERAL), nameKeys(categories));
    }

    /**
     * Bug: the stat columns missing from General, on a tab of their own, or before the short settings
     */
    @Test
    void t524_generalEndsWithTheStatColumns() {
        List<Setting<?>> generalSettings = List.of(ClientSettings.TIME_FORMAT, ClientSettings.HEADER_STYLE, ClientSettings.STAT_COLUMNS);

        List<SettingsCategory> guest = SettingsCategory.all(client, Optional.empty());
        List<SettingsCategory> host = SettingsCategory.all(client, Optional.of(new FakeHostedServer(server)));

        assertEquals(List.of(GENERAL), nameKeys(guest));
        assertEquals(generalSettings, settingsOf(guest.get(0)));
        assertEquals(List.of(GENERAL, SERVER), nameKeys(host));
        assertEquals(generalSettings, settingsOf(host.get(0)));
    }

    /**
     * Bug: the host's server settings missing, one of them left out, or the tabs in another order than the spec's
     */
    @Test
    void t381_withHostedServerGeneralThenServer() {
        List<SettingsCategory> categories = SettingsCategory.all(client, Optional.of(new FakeHostedServer(server)));

        assertEquals(List.of(GENERAL, SERVER), nameKeys(categories));
        assertEquals(List.of(ClientSettings.TIME_FORMAT, ClientSettings.HEADER_STYLE, ClientSettings.STAT_COLUMNS), settingsOf(categories.get(0)));
        assertEquals(List.of(ServerSettings.REFRESH_INTERVAL, ServerSettings.BUDGET_CAPACITY), settingsOf(categories.get(1)));
    }

    /**
     * Bug: a server setting linked to the client page, where it has no entry
     */
    @Test
    void t551_eachTabNamesItsDocsPage() {
        List<SettingsCategory> categories = SettingsCategory.all(client, Optional.of(new FakeHostedServer(server)));

        assertEquals("players/configuration", categories.get(0).docsPage());
        assertEquals("admins/configuration", categories.get(1).docsPage());
    }

    /**
     * Bug: a tab saving into another file, or a change kept in memory only
     */
    @Test
    void t382_clientChangeIsSaved() throws IOException {
        List<SettingsCategory> categories = SettingsCategory.all(client, Optional.empty());

        category(categories, GENERAL).save().accept(Map.of(ClientSettings.TIME_FORMAT, TimeFormat.DECIMAL));

        assertEquals(TimeFormat.DECIMAL, client.get(ClientSettings.TIME_FORMAT));
        assertEquals("decimal", file(ClientSettings.FILE_NAME).get(ClientSettings.TIME_FORMAT.key()).getAsString());
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: an entry bound to another setting, or a change that goes around HostedServer.set and so around the server thread
     */
    @ParameterizedTest
    @MethodSource("serverChanges")
    void t383_serverChangeGoesThroughHostedServer(IntegerSetting setting, int value) throws IOException {
        FakeHostedServer hosted = new FakeHostedServer(server);
        SettingsCategory serverTab = category(SettingsCategory.all(client, Optional.of(hosted)), SERVER);
        SettingEntry<Integer> entry = entry(serverTab, setting);

        serverTab.save().accept(Map.of(setting, value));

        assertEquals(List.of(Map.of(setting, value)), hosted.changed, "set calls");
        assertEquals(value, entry.current().get());
        assertEquals(value, file(ServerSettings.FILE_NAME).get(setting.key()).getAsInt());
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: a getter that captured the value when the content was built
     */
    @Test
    void t384_currentReadsTheLiveValue() {
        List<SettingsCategory> categories = SettingsCategory.all(client, Optional.of(new FakeHostedServer(server)));
        SettingEntry<TimeFormat> timeFormat = entry(category(categories, GENERAL), ClientSettings.TIME_FORMAT);
        SettingEntry<Integer> refreshInterval = entry(category(categories, SERVER), ServerSettings.REFRESH_INTERVAL);
        SettingEntry<Integer> budgetCapacity = entry(category(categories, SERVER), ServerSettings.BUDGET_CAPACITY);

        client.set(ClientSettings.TIME_FORMAT, TimeFormat.DIGITAL);
        server.set(ServerSettings.REFRESH_INTERVAL, 5000);
        server.set(ServerSettings.BUDGET_CAPACITY, 7);

        assertEquals(TimeFormat.DIGITAL, timeFormat.current().get());
        assertEquals(5000, refreshInterval.current().get());
        assertEquals(7, budgetCapacity.current().get());
    }
}
