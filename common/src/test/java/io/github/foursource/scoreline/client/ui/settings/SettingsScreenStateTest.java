package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

/**
 * The pending values, Save, Reset and the search of the settings screen, over entries whose values live in the test, so every call of an entry's {@code change} is seen.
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

    /** Translates a key to its English text; a key without one stays as it is, as Minecraft's language does. */
    private static final Function<String, String> TRANSLATE = key -> ENGLISH.getOrDefault(key, key);

    /** Every call of an entry's {@code change}, as {@code key=value}, in order. */
    private final List<String> saved = new ArrayList<>();

    private FakeValue<TimeFormat> timeFormat;
    private FakeValue<Integer> refresh;
    private FakeValue<Integer> burst;
    private SettingsCategory general;
    private SettingsCategory server;
    private SettingsScreenState state;

    /** Builds a General tab with the time format and a Server tab with the refresh interval and the burst, each at its default, and the state over them. */
    @BeforeEach
    void buildState() {
        timeFormat = new FakeValue<>(ClientSettings.TIME_FORMAT, TimeFormat.LABELED);
        refresh = new FakeValue<>(ServerSettings.REFRESH_INTERVAL, 1000);
        burst = new FakeValue<>(ServerSettings.BUDGET_CAPACITY, 5);
        general = new SettingsCategory("scoreline.settings.category.general", "players/configuration", List.of(timeFormat.entry));
        server = new SettingsCategory("scoreline.settings.category.server", "admins/configuration", List.of(refresh.entry, burst.entry));
        state = new SettingsScreenState(new SettingsScreenContent(List.of(general, server)), TRANSLATE);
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
        assertEquals(List.of(), saved);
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
     * Bug: a setting saved twice, an untouched one saved, or the server change before the client's
     */
    @Test
    void t468_saveAppliesPendingValuesInTabOrder() {
        // Changed in the opposite order of the tabs, so saving in the order of the changes fails
        state.change(refresh.entry, 2000);
        state.change(timeFormat.entry, TimeFormat.DIGITAL);

        state.save();

        assertEquals(List.of("timeFormat=DIGITAL", "refreshIntervalMillis=2000"), saved);
        assertEquals(0, state.changeCount());
        assertEquals(TimeFormat.DIGITAL, state.value(timeFormat.entry));
        assertEquals(2000, state.value(refresh.entry));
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
        assertEquals(List.of(), saved);
    }

    /**
     * Bug: the search limited to one tab, an empty field showing nothing, or a field of spaces listing every setting instead of the tab
     */
    @Test
    void t470_searchFindsSettingsOfEveryTab() {
        List<SearchHit> hits = state.search("refr");

        assertEquals(new SearchHit(server, refresh.entry), hits.get(0));
        assertEquals(List.of(), state.search(""));
        assertEquals(List.of(), state.search("  "));
    }

    /**
     * Bug: descriptions not searched
     */
    @Test
    void t471_searchFindsWordsOfTheDescription() {
        assertEquals(List.of(new SearchHit(server, burst.entry)), state.search("zebra"));
    }

    /**
     * Bug: the tab bar built from no tabs or other ones
     */
    @Test
    void t539_categoriesAreTheContentsTabs() {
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
        SettingsCategory burstFirst = new SettingsCategory("scoreline.settings.category.server", "admins/configuration", List.of(burst.entry, refresh.entry));
        SettingsScreenState burstFirstState = new SettingsScreenState(new SettingsScreenContent(List.of(general, burstFirst)), TRANSLATE);

        assertEquals(List.of(refresh.entry, burst.entry), burstFirstState.shownEntries("refresh interval", burstFirst));
    }

    /**
     * A setting's value held by the test, with the entry that reads and changes it.
     *
     * @param <T> the setting's value type
     */
    private final class FakeValue<T> {
        /** The current value, as the entry's {@code current} reads it. */
        T value;

        /** The entry bound to {@link #value}; its {@code change} also records the call in {@link #saved}. */
        final SettingEntry<T> entry;

        /**
         * Binds a setting to a value held here.
         *
         * @param setting the setting's definition
         * @param initial the current value at the start
         */
        FakeValue(Setting<T> setting, T initial) {
            value = initial;
            entry = new SettingEntry<>(setting, () -> value, newValue -> {
                saved.add(setting.key() + "=" + newValue);
                value = newValue;
            });
        }
    }
}
