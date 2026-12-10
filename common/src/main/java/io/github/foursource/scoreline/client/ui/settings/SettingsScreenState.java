package io.github.foursource.scoreline.client.ui.settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.ui.text.FuzzyQuery;
import io.github.foursource.scoreline.client.ui.text.SearchFields;
import io.github.foursource.scoreline.settings.Setting;

/**
 * Everything the settings screen shows: the pending values, Reset's state and the rows of a tab or a search. The screen only draws what this decides.
 * <p>
 * Built when the screen opens. Changes stay pending until {@link #save()}; Discard drops the state with them.
 */
public final class SettingsScreenState {
    /** The search weight of a setting's key in the file. */
    private static final int KEY_WEIGHT = 3;
    /** The search weight of a setting's translated name. */
    private static final int NAME_WEIGHT = 3;
    /** The search weight of a setting's translated description, the lowest, as a description may name other settings. */
    private static final int DESCRIPTION_WEIGHT = 1;
    /** The search weight of the version a setting arrived in. */
    private static final int VERSION_WEIGHT = 2;

    /** The tabs and their settings. */
    private final List<SettingsCategory> categories;
    /** The values changed in the screen and not yet saved; an entry without a pending value shows its current one. Keyed by identity, as an entry is one object of a tab. */
    private final Map<SettingEntry<?>, Object> pendingChanges;
    /** Every setting of every tab with its folded texts, in tab order, so equal search scores keep that order. */
    private final List<Searchable> searchables;
    /** The setting last under the pointer or with the keyboard focus, which the panel keeps showing; {@code null} before the first or after {@link #forgetPointed()}. */
    private @Nullable SettingEntry<?> pointed;

    /**
     * Creates the state and folds each setting's translated name and description for the search, once: the language cannot change while the screen is open.
     *
     * @param categories the tabs and their settings
     * @param translate turns a translation key into the text of the game's language
     */
    public SettingsScreenState(List<SettingsCategory> categories, Function<String, String> translate) {
        this.categories = categories;
        pendingChanges = new IdentityHashMap<>();
        searchables = new ArrayList<>();
        for (SettingsCategory category : categories) {
            for (SettingEntry<?> entry : category.entries()) {
                Setting<?> setting = entry.setting();
                // Separate fields, never one joined text, so a word cannot match across the end of one into the next. The key finds a setting by the name the configuration reference
                // gives, in any language; the version finds the settings of one release. Name and key weigh most, so a description that mentions another setting ranks below that setting
                SearchFields fields = SearchFields.of(List.of(setting.key(), translate.apply(setting.nameKey()), translate.apply(setting.descriptionKey()), setting.since()),
                        List.of(KEY_WEIGHT, NAME_WEIGHT, DESCRIPTION_WEIGHT, VERSION_WEIGHT));
                searchables.add(new Searchable(category, entry, fields));
            }
        }
    }

    /**
     * The screen's tabs.
     *
     * @return the tabs, in the order they are shown
     */
    public List<SettingsCategory> categories() {
        return categories;
    }

    /**
     * The value a setting's control shows.
     *
     * @param entry the setting
     * @param <T> the setting's value type
     * @return the pending value, else the current one, read anew on each call so a change made elsewhere shows
     */
    public <T> T value(SettingEntry<T> entry) {
        if (pendingChanges.containsKey(entry)) {
            return pending(entry);
        }
        return entry.current().get();
    }

    /**
     * Makes a value pending, as the nearest allowed one; Save applies it. A value equal to the current one removes the pending change, so Save does not write it again.
     *
     * @param entry the setting
     * @param value the value the player chose
     * @param <T> the setting's value type
     */
    public <T> void change(SettingEntry<T> entry, T value) {
        T normalized = entry.setting().normalize(value);
        if (Objects.equals(normalized, entry.current().get())) {
            pendingChanges.remove(entry);
        }
        else {
            pendingChanges.put(entry, normalized);
        }
    }

    /**
     * Makes the setting's default pending, as {@link #change} does.
     *
     * @param entry the setting
     * @param <T> the setting's value type
     */
    public <T> void reset(SettingEntry<T> entry) {
        change(entry, entry.setting().defaultValue());
    }

    /**
     * Tells whether the shown value is the default, so Reset would change nothing.
     *
     * @param entry the setting
     * @param <T> the setting's value type
     * @return whether {@link #value} equals the setting's default
     */
    public <T> boolean isDefault(SettingEntry<T> entry) {
        return Objects.equals(value(entry), entry.setting().defaultValue());
    }

    /**
     * Counts the pending values, for Save's label.
     *
     * @return the number of settings Save would apply a value to; 0 when Save would apply nothing
     */
    public int changeCount() {
        return pendingChanges.size();
    }

    /**
     * Tells whether a setting has a pending value, so the screen marks it.
     *
     * @param entry the setting
     * @return whether Save would apply a value to it
     */
    public boolean isChanged(SettingEntry<?> entry) {
        return pendingChanges.containsKey(entry);
    }

    /**
     * Tells whether one of a tab's settings has a pending value, so the screen marks the tab.
     *
     * @param category the tab
     * @return whether Save would apply a value to one of its settings
     */
    public boolean hasChanges(SettingsCategory category) {
        return category.entries().stream().anyMatch(this::isChanged);
    }

    /**
     * Saves every pending value, then forgets them. Each file's changes go to its tabs' shared {@code save} in one map, so each file is written once; the files follow the order of their first tab, so
     * the client's settings are saved before a server change that may wait for the server thread. Each map is new and never touched again, as the server's may be read on the server thread after the
     * wait timed out.
     */
    public void save() {
        Map<Consumer<Map<Setting<?>, Object>>, Map<Setting<?>, Object>> byFile = new LinkedHashMap<>();
        for (SettingsCategory category : categories) {
            for (SettingEntry<?> entry : category.entries()) {
                if (pendingChanges.containsKey(entry)) {
                    byFile.computeIfAbsent(category.save(), file -> new HashMap<>()).put(entry.setting(), pendingChanges.get(entry));
                }
            }
        }
        byFile.forEach(Consumer::accept);
        pendingChanges.clear();
    }

    /**
     * Finds settings of every tab by their key, name, description and version.
     *
     * @param query the text of the search field
     * @return the matching settings, best first, equal scores in tab order; empty for a query without words
     */
    private List<Searchable> search(String query) {
        FuzzyQuery fuzzyQuery = FuzzyQuery.of(query);
        if (fuzzyQuery.isEmpty()) {
            return List.of();
        }
        return FuzzyQuery.rank(searchables, fuzzyQuery, Searchable::fields);
    }

    /**
     * The settings the list shows. Whether the search field holds words is {@link FuzzyQuery}'s rule, so the screen never decides it.
     *
     * @param query the text of the search field
     * @param selected the selected tab
     * @return the selected tab's settings for a query without words, else the search's hits in that tab, best first, which may be none
     */
    public List<SettingEntry<?>> shownEntries(String query, SettingsCategory selected) {
        if (FuzzyQuery.of(query).isEmpty()) {
            return selected.entries();
        }
        return search(query).stream().filter(hit -> hit.category().equals(selected)).<SettingEntry<?>>map(Searchable::entry).toList();
    }

    /**
     * The number of a tab's settings the search finds, for the tab's title, so the hits of other tabs stay in sight.
     *
     * @param query the text of the search field
     * @param category the tab
     * @return the number of hits in the tab; empty for a query without words, where the titles show no count
     */
    public OptionalInt hitCount(String query, SettingsCategory category) {
        if (FuzzyQuery.of(query).isEmpty()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of((int) search(query).stream().filter(hit -> hit.category().equals(category)).count());
    }

    /**
     * Remembers the setting under the pointer or with the keyboard focus, so the panel keeps showing it after the pointer leaves it, for example on the way to the panel.
     *
     * @param entry the setting
     */
    public void point(SettingEntry<?> entry) {
        pointed = entry;
    }

    /** Forgets the remembered setting, when another tab is selected or the search text changes, so the panel shows the list's first row, the best match while a search is typed. */
    public void forgetPointed() {
        pointed = null;
    }

    /**
     * The setting the description panel shows.
     *
     * @param shown the rows the list shows, in order
     * @return the remembered setting while the list shows it, else the first shown row; empty when there is neither
     */
    public Optional<SettingEntry<?>> described(List<SettingEntry<?>> shown) {
        // A setting the list no longer shows would link to the docs page of the tab now selected
        if (pointed != null && shown.contains(pointed)) {
            return Optional.of(pointed);
        }
        return shown.stream().findFirst();
    }

    /**
     * An entry's pending value with its type.
     *
     * @param entry the setting, which has a pending value
     * @param <T> the setting's value type
     * @return the pending value
     */
    @SuppressWarnings("unchecked") // change() is the only writer and stores a T for a SettingEntry<T>
    private <T> T pending(SettingEntry<T> entry) {
        return (T) pendingChanges.get(entry);
    }

    /**
     * One setting as the search sees it.
     *
     * @param category the tab the setting belongs to
     * @param entry the setting
     * @param fields its folded key, name, description and version, with their weights
     */
    private record Searchable(SettingsCategory category, SettingEntry<?> entry, SearchFields fields) {}
}
