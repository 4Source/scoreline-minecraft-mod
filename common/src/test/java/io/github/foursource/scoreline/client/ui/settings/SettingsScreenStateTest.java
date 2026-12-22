package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

/**
 * The pending values, Save, Reset and the search of the settings screen, over entries whose values live in the test, so every save of a tab's file is seen.
 */
public class SettingsScreenStateTest {
    /**
     * The English names and descriptions of the three settings, as the language file holds them, except that burst's description ends in "zebra": its letters z and b occur in no other text of the
     * test, nor in any name, key or version, so only a search of descriptions finds it.
     */
    private static final Map<String, String> ENGLISH = Map.of(ClientSettings.TIME_FORMAT.nameKey(), "Time format", ClientSettings.TIME_FORMAT.descriptionKey(),
            "How time stats such as the playtime are shown in the player list.", ServerSettings.REFRESH_INTERVAL.nameKey(), "Refresh interval", ServerSettings.REFRESH_INTERVAL.descriptionKey(),
            "How often players' stats are refreshed while they hold TAB. A shorter interval shows changes sooner and sends more data. A change reaches every player with Scoreline at once.",
            ServerSettings.BUDGET_CAPACITY.nameKey(), "Request burst", ServerSettings.BUDGET_CAPACITY.descriptionKey(),
            "How many requests a player may send in a row, for example when pressing TAB again, before the refresh interval limits them, like a zebra.");

    /** Play time, the first column's default. */
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";
    /** Deaths, the second column's default. */
    private static final String DEATHS = "minecraft.custom:minecraft.deaths";

    /** Translates a key to its English text; a key without one stays as it is, as Minecraft's language does. */
    private static final Function<String, String> TRANSLATE = key -> ENGLISH.getOrDefault(key, key);

    /** Every save of a file, in order. */
    private final List<Save> saves = new ArrayList<>();

    /** The client's file, which every client tab saves to. */
    private FakeFile clientFile;
    /** The hosted server's file. */
    private FakeFile serverFile;

    private FakeValue<TimeFormat> timeFormat;
    private FakeValue<Integer> refresh;
    private FakeValue<Integer> burst;
    private SettingsCategory general;
    private SettingsCategory server;
    private SettingsScreenState state;

    /** Builds a General tab with the time format and a Server tab with the refresh interval and the burst, each at its default, and the state over them. */
    @BeforeEach
    void buildState() {
        clientFile = new FakeFile("client");
        serverFile = new FakeFile("server");
        timeFormat = new FakeValue<>(clientFile, ClientSettings.TIME_FORMAT, TimeFormat.LABELED);
        refresh = new FakeValue<>(serverFile, ServerSettings.REFRESH_INTERVAL, 1000);
        burst = new FakeValue<>(serverFile, ServerSettings.BUDGET_CAPACITY, 5);
        general = new SettingsCategory("scoreline.settings.category.general", "players/configuration", List.of(timeFormat.entry), clientFile);
        server = new SettingsCategory("scoreline.settings.category.server", "admins/configuration", List.of(refresh.entry, burst.entry), serverFile);
        state = new SettingsScreenState(List.of(general, server), TRANSLATE);
    }

    /**
     * The stat columns in the client's file.
     *
     * @param current the current value, one entry per column
     * @return the value with its entry
     */
    private FakeValue<List<String>> statColumns(List<String> current) {
        return new FakeValue<>(clientFile, ClientSettings.STAT_COLUMNS, current);
    }

    /**
     * A state as the screen builds it when it opens, over a General tab that holds only the stat columns.
     *
     * @param columns the stat columns
     * @return a new state without pending changes
     */
    private SettingsScreenState openWith(FakeValue<List<String>> columns) {
        return new SettingsScreenState(List.of(new SettingsCategory("scoreline.settings.category.general", "players/configuration", List.of(columns.entry), clientFile)), TRANSLATE);
    }

    /**
     * Bug: a stale copy shown after a change made elsewhere
     */
    @Test
    void t464_untouchedValueFollowsTheSupplier() {
        assertEquals(TimeFormat.LABELED, state.value(timeFormat.entry));

        timeFormat.value = TimeFormat.DECIMAL;

        assertEquals(TimeFormat.DECIMAL, state.value(timeFormat.entry));
    }

    /**
     * Bug: a change applied before Save, so Discard cannot undo it
     */
    @Test
    void t465_changeIsPendingUntilSave() {
        state.change(timeFormat.entry, TimeFormat.DIGITAL);

        assertEquals(TimeFormat.DIGITAL, state.value(timeFormat.entry));
        assertEquals(1, state.changeCount());
        assertEquals(List.of(), saves);
        assertEquals(TimeFormat.LABELED, timeFormat.value);
    }

    /**
     * Bug: a value off the steps or out of range reaching Save
     */
    @Test
    void t466_changeNormalizesTheValue() {
        state.change(refresh.entry, 75);

        // 75 lies halfway between the steps 50 and 100, and halfway rounds up
        assertEquals(100, state.value(refresh.entry));
        assertEquals(ServerSettings.REFRESH_INTERVAL.normalize(75), state.value(refresh.entry));
    }

    /**
     * Bug: Save writing (and a server resending hellos for) an unchanged value
     */
    @Test
    void t467_changeBackToCurrentIsNoChange() {
        state.change(timeFormat.entry, TimeFormat.DIGITAL);
        state.change(timeFormat.entry, TimeFormat.LABELED);

        assertEquals(0, state.changeCount());
        assertEquals(TimeFormat.LABELED, state.value(timeFormat.entry));
    }

    /**
     * Bug: a file written once per setting; an untouched setting saved; the server change before the client's
     */
    @Test
    void t468_saveWritesEachFileOnceInTabOrder() {
        // A second client tab on the same file, so the state must group the tabs by their file, not save each tab
        FakeValue<ColumnHeaderStyle> headerStyle = new FakeValue<>(clientFile, ClientSettings.HEADER_STYLE, ColumnHeaderStyle.ICON_NAME_AND_TYPE);
        SettingsCategory looks = new SettingsCategory("scoreline.settings.category.looks", "players/configuration", List.of(headerStyle.entry), clientFile);
        SettingsScreenState twoClientTabs = new SettingsScreenState(List.of(general, server, looks), TRANSLATE);
        // Changed in the opposite order of the files, so saving in the order of the changes fails
        twoClientTabs.change(refresh.entry, 2000);
        twoClientTabs.change(headerStyle.entry, ColumnHeaderStyle.NAME_AND_TYPE);
        twoClientTabs.change(timeFormat.entry, TimeFormat.DIGITAL);

        twoClientTabs.save();

        assertEquals(List.of(new Save("client", Map.of(ClientSettings.TIME_FORMAT, TimeFormat.DIGITAL, ClientSettings.HEADER_STYLE, ColumnHeaderStyle.NAME_AND_TYPE)),
                new Save("server", Map.of(ServerSettings.REFRESH_INTERVAL, 2000))), saves);
        assertEquals(0, twoClientTabs.changeCount());
        assertEquals(TimeFormat.DIGITAL, twoClientTabs.value(timeFormat.entry));
        assertEquals(ColumnHeaderStyle.NAME_AND_TYPE, twoClientTabs.value(headerStyle.entry));
        assertEquals(2000, twoClientTabs.value(refresh.entry));
    }

    /**
     * Bug: Reset inactive when it would help, or not setting the default
     */
    @Test
    void t469_resetGivesTheDefault() {
        timeFormat.value = TimeFormat.DIGITAL;
        assertFalse(state.isDefault(timeFormat.entry));

        state.reset(timeFormat.entry);

        assertEquals(ClientSettings.TIME_FORMAT.defaultValue(), state.value(timeFormat.entry));
        assertTrue(state.isDefault(timeFormat.entry));
        assertEquals(1, state.changeCount(), "the reset waits for Save");
        assertEquals(List.of(), saves);
    }

    /**
     * Bug: the search limited to one tab, an empty field showing nothing, or a field of spaces listing every setting instead of the tab
     */
    @Test
    void t470_searchFindsSettingsOfEveryTab() {
        assertEquals(refresh.entry, state.shownEntries("refr", server).get(0));
        assertEquals(OptionalInt.of(0), state.hitCount("refr", general));
        assertEquals(OptionalInt.empty(), state.hitCount("", server));
        assertEquals(OptionalInt.empty(), state.hitCount("  ", server));
    }

    /**
     * Bug: descriptions not searched
     */
    @Test
    void t471_searchFindsWordsOfTheDescription() {
        assertEquals(List.of(burst.entry), state.shownEntries("zebra", server));
        assertEquals(OptionalInt.of(1), state.hitCount("zebra", server));
    }

    /**
     * Bug: the tab bar built from no tabs or other ones
     */
    @Test
    void t539_categoriesAreTheGivenTabs() {
        assertEquals(List.of(general, server), state.categories());
    }

    /**
     * Bug: the screen deciding by isBlank, so a no-break space shows an empty search instead of the tab; hits of other tabs in the list; a search without hits showing the tab
     */
    @Test
    void t536_shownEntriesAreTheTabOrItsHits() {
        assertEquals(List.of(timeFormat.entry), state.shownEntries("", general));
        assertEquals(List.of(refresh.entry, burst.entry), state.shownEntries("  ", server));
        // FuzzyQuery splits at Unicode whitespace, which the no-break space is; String.isBlank does not count it
        assertEquals(List.of(refresh.entry, burst.entry), state.shownEntries(" ", server));
        assertEquals(List.of(burst.entry), state.shownEntries("zebra", server));
        assertEquals(List.of(), state.shownEntries("zebra", general));
        assertEquals(List.of(refresh.entry, burst.entry), state.shownEntries("refr", server));
        assertEquals(List.of(), state.shownEntries("zzz", server));
    }

    /**
     * Bug: a tab's count from another tab; a count shown for an empty field; key or version not searched
     */
    @Test
    void t541_hitCountPerTab() {
        assertEquals(OptionalInt.of(2), state.hitCount("refr", server));
        assertEquals(OptionalInt.of(0), state.hitCount("refr", general));
        assertEquals(OptionalInt.empty(), state.hitCount("", server));
        assertEquals(OptionalInt.empty(), state.hitCount("  ", server));
        // Only the key holds "timeformat" as one word; the version is the only text both server settings share
        assertEquals(OptionalInt.of(1), state.hitCount("timeformat", general));
        assertEquals(OptionalInt.of(2), state.hitCount("v0.4", server));
    }

    /**
     * Bug: a marker shown on the wrong row or tab, or left after Save
     */
    @Test
    void t542_changedEntriesAndTabs() {
        state.change(refresh.entry, 2000);

        assertTrue(state.isChanged(refresh.entry));
        assertFalse(state.isChanged(burst.entry));
        assertTrue(state.hasChanges(server));
        assertFalse(state.hasChanges(general));

        state.change(refresh.entry, 1000);

        assertFalse(state.isChanged(refresh.entry));
        assertFalse(state.hasChanges(server));

        state.change(timeFormat.entry, TimeFormat.DIGITAL);
        state.save();

        assertFalse(state.isChanged(timeFormat.entry));
        assertFalse(state.hasChanges(general));
    }

    /**
     * Bug: Save's count off, or counting a change taken back
     */
    @Test
    void t547_changeCountCountsPendingSettings() {
        state.change(refresh.entry, 2000);
        state.change(timeFormat.entry, TimeFormat.DIGITAL);

        assertEquals(2, state.changeCount());

        state.change(refresh.entry, 1000);

        assertEquals(1, state.changeCount());
    }

    /**
     * Bug: the panel blank before the pointer moves, a remembered setting dropped while the pointer crosses to the panel, kept after the search changed, or described after the list stopped showing
     * it, so its docs link names the page of another tab
     */
    @Test
    void t548_describedIsThePointedElseTheFirstRow() {
        List<SettingEntry<?>> serverRows = List.of(refresh.entry, burst.entry);
        assertEquals(Optional.of(refresh.entry), state.described(serverRows));

        state.point(burst.entry);

        assertEquals(Optional.of(burst.entry), state.described(serverRows));
        assertEquals(Optional.of(timeFormat.entry), state.described(List.of(timeFormat.entry)), "the list no longer shows it");

        state.forgetPointed();

        assertEquals(Optional.of(refresh.entry), state.described(serverRows));
        assertEquals(Optional.empty(), state.described(List.of()));
    }

    /**
     * Bug: the state's fields without weights, so a description that names a setting ranks above the setting
     */
    @Test
    void t549_nameRanksAboveADescriptionThatMentionsIt() {
        // Burst first, so equal scores would keep it first; its description mentions the refresh interval
        SettingsCategory burstFirst = new SettingsCategory("scoreline.settings.category.server", "admins/configuration", List.of(burst.entry, refresh.entry), serverFile);
        SettingsScreenState burstFirstState = new SettingsScreenState(List.of(general, burstFirst), TRANSLATE);

        assertEquals(List.of(refresh.entry, burst.entry), burstFirstState.shownEntries("refresh interval", burstFirst));
    }

    /**
     * Bug: picking the current stat counted as a change
     */
    @Test
    void t527_pickingTheCurrentStatIsNoChange() {
        FakeValue<List<String>> columns = statColumns(ClientSettings.STAT_COLUMNS.defaultValue());
        SettingsScreenState columnsState = openWith(columns);

        columnsState.pickColumn(columns.entry, 1, DEATHS);

        assertEquals(0, columnsState.changeCount());
        assertEquals(List.of(PLAY_TIME, DEATHS, "", "", "", ""), columnsState.value(columns.entry));
    }

    /**
     * Bug: a swap applied before Save, or counted as two changes
     */
    @Test
    void t528_swapIsOneChangePendingUntilSave() {
        FakeValue<List<String>> columns = statColumns(ClientSettings.STAT_COLUMNS.defaultValue());
        SettingsScreenState discarded = openWith(columns);

        discarded.pickColumn(columns.entry, 0, DEATHS);

        assertEquals(1, discarded.changeCount());
        assertTrue(discarded.isChanged(columns.entry));

        // Discard drops the state; the screen opens with a new one
        SettingsScreenState reopened = openWith(columns);

        assertEquals(List.of(), saves);
        assertEquals(List.of(PLAY_TIME, DEATHS, "", "", "", ""), reopened.value(columns.entry));

        reopened.pickColumn(columns.entry, 0, DEATHS);
        reopened.save();

        assertEquals(List.of(new Save("client", Map.of(ClientSettings.STAT_COLUMNS, List.of(DEATHS, PLAY_TIME, "", "", "", "")))), saves);
    }

    /**
     * Bug: a reset making two columns show one stat; Reset active on a column at its default
     */
    @Test
    void t529_resetColumnSwapsWithTheColumnThatHasTheDefault() {
        FakeValue<List<String>> columns = statColumns(List.of(DEATHS, "", "", PLAY_TIME, "", ""));
        SettingsScreenState columnsState = openWith(columns);

        assertFalse(columnsState.isColumnDefault(columns.entry, 0), "column 1 shows deaths");
        assertFalse(columnsState.isColumnDefault(columns.entry, 1), "column 2 is empty");
        assertTrue(columnsState.isColumnDefault(columns.entry, 2), "column 3 is empty by default");

        columnsState.resetColumn(columns.entry, 0);

        assertEquals(List.of(PLAY_TIME, "", "", DEATHS, "", ""), columnsState.value(columns.entry));
        assertTrue(columnsState.isColumnDefault(columns.entry, 0), "column 1 after its reset");
    }

    /**
     * Bug: a group open when the screen opens; a search hit hidden in a folded group; a blank query treated as a search
     */
    @Test
    void t566_groupIsFoldedUnlessOpenedOrSearched() {
        FakeValue<List<String>> columns = statColumns(ClientSettings.STAT_COLUMNS.defaultValue());
        SettingsScreenState columnsState = openWith(columns);

        assertFalse(columnsState.isOpen(columns.entry, ""), "a new state");
        assertTrue(columnsState.isOpen(columns.entry, "col"), "folded, with a search");
        assertFalse(columnsState.isOpen(columns.entry, "  "), "folded, with a blank query");

        columnsState.toggleOpen(columns.entry, "");

        assertTrue(columnsState.isOpen(columns.entry, ""), "opened");
        assertFalse(openWith(columns).isOpen(columns.entry, ""), "a new state while the old one is open");

        columnsState.toggleOpen(columns.entry, "");

        assertFalse(columnsState.isOpen(columns.entry, ""), "folded again");
    }

    /**
     * Bug: a heading that does nothing during a search, a fold lost when the search text changes, a fold that outlives its search, or a fold during a search that opens or folds the group once the
     * search is cleared
     */
    @ParameterizedTest
    @CsvSource({ "false, ''", "true, ''", "false, '  '", "true, '  '" })
    void t739_foldDuringSearchLastsUntilTheSearchIsCleared(boolean isOpenBefore, String cleared) {
        FakeValue<List<String>> columns = statColumns(ClientSettings.STAT_COLUMNS.defaultValue());
        SettingsScreenState columnsState = openWith(columns);
        if (isOpenBefore) {
            columnsState.toggleOpen(columns.entry, "  ");
        }

        columnsState.toggleOpen(columns.entry, "col");

        assertFalse(columnsState.isOpen(columns.entry, "col"), "folded during the search");
        assertEquals(isOpenBefore, columnsState.isOpen(columns.entry, ""), "without a search, after the fold");

        columnsState.toggleOpen(columns.entry, "col");

        assertTrue(columnsState.isOpen(columns.entry, "col"), "opened again during the search");
        assertEquals(isOpenBefore, columnsState.isOpen(columns.entry, ""), "without a search, after opening again");

        columnsState.toggleOpen(columns.entry, "col");
        columnsState.changeSearch("colu");

        assertFalse(columnsState.isOpen(columns.entry, "colu"), "folded, after the search text changed");

        columnsState.changeSearch(cleared);

        assertEquals(isOpenBefore, columnsState.isOpen(columns.entry, cleared), "after the search was cleared");
        assertTrue(columnsState.isOpen(columns.entry, "col"), "in a new search");
    }

    /**
     * Bug: the default of a column the pointer has left for the heading, another tab's setting shown with a column's default, or no column remembered while the pointer crosses to the panel
     */
    @Test
    void t587_describedColumnIsThePointedOne() {
        FakeValue<List<String>> columns = statColumns(ClientSettings.STAT_COLUMNS.defaultValue());
        SettingsScreenState columnsState = openWith(columns);
        List<SettingEntry<?>> shown = List.of(columns.entry);
        assertEquals(OptionalInt.empty(), columnsState.describedColumn(shown), "a new state");

        columnsState.pointColumn(columns.entry, 2);

        assertEquals(Optional.of(columns.entry), columnsState.described(shown));
        assertEquals(OptionalInt.of(2), columnsState.describedColumn(shown));
        assertEquals(OptionalInt.empty(), columnsState.describedColumn(List.of(timeFormat.entry)), "the list no longer shows it");

        columnsState.point(columns.entry);

        assertEquals(OptionalInt.empty(), columnsState.describedColumn(shown), "the heading");

        columnsState.pointColumn(columns.entry, 2);
        columnsState.forgetPointed();

        assertEquals(OptionalInt.empty(), columnsState.describedColumn(shown), "forgotten");
    }

    /**
     * Bug: an entry of another setting failing later as a ClassCastException, or its value replaced by a list
     */
    @Test
    void t586_pickColumnRefusesAnotherSettingsEntry() {
        @SuppressWarnings("unchecked") // Wrong on purpose: the compiler refuses the entry without the cast
        SettingEntry<List<String>> notColumns = (SettingEntry<List<String>>) (SettingEntry<?>) timeFormat.entry;

        assertThrows(IllegalArgumentException.class, () -> state.pickColumn(notColumns, 0, DEATHS));
        assertEquals(0, state.changeCount());
    }

    /**
     * One save of a file: its name and the changes handed over, as the state handed them.
     *
     * @param file the file's name in the test
     * @param changes the changes of that save
     */
    private record Save(String file, Map<Setting<?>, Object> changes) {}

    /**
     * A config file held by the test: the {@code save} of its tabs, which records each save and writes the changes into its values.
     */
    private final class FakeFile implements Consumer<Map<Setting<?>, Object>> {
        /** The file's name in {@link #saves}. */
        private final String name;
        /** The values this file holds. */
        private final List<FakeValue<?>> values = new ArrayList<>();

        /**
         * Creates an empty file.
         *
         * @param name the file's name in {@link #saves}
         */
        FakeFile(String name) {
            this.name = name;
        }

        /**
         * Records the save, keeping the state's map itself, so a map the state changes after handing it over shows here; then writes each change into its value.
         *
         * @param changes the changes of one save
         */
        @Override
        public void accept(Map<Setting<?>, Object> changes) {
            saves.add(new Save(name, changes));
            for (FakeValue<?> value : values) {
                value.takeFrom(changes);
            }
        }
    }

    /**
     * A setting's value held by the test, with the entry that reads it.
     *
     * @param <T> the setting's value type
     */
    private final class FakeValue<T> {
        /** The current value, as the entry's {@code current} reads it. */
        T value;

        /** The entry bound to {@link #value}. */
        final SettingEntry<T> entry;

        /**
         * Binds a setting to a value held here, in the given file.
         *
         * @param file the file that holds the value and saves it
         * @param setting the setting's definition
         * @param initial the current value at the start
         */
        FakeValue(FakeFile file, Setting<T> setting, T initial) {
            value = initial;
            entry = new SettingEntry<>(setting, () -> value);
            file.values.add(this);
        }

        /**
         * Takes this setting's new value from a save, if the save holds one.
         *
         * @param changes the changes of one save
         */
        @SuppressWarnings("unchecked")
        void takeFrom(Map<Setting<?>, Object> changes) {
            if (changes.containsKey(entry.setting())) {
                // Safe: the state hands each setting a value of its own type
                value = (T) changes.get(entry.setting());
            }
        }
    }
}
