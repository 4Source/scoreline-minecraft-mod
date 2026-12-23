package io.github.foursource.scoreline.client.ui.statpicker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.HeadingRow;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.Opening;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.StatRow;
import io.github.foursource.scoreline.client.ui.text.FuzzyQuery;
import io.github.foursource.scoreline.client.ui.text.SearchFields;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.net.wire.StatText;

/**
 * Everything the stat picker shows: the rows of each tab, what the search finds, which items are open and which columns already show a stat. The screen only draws what this decides.
 * <p>
 * Built when the picker opens, for one column.
 */
public final class StatPickerState {
    /** The edited column's index for a caller without columns: nothing is marked, and there is nothing to clear. */
    public static final int NO_COLUMN = -1;
    /** The search weight of a stat's translated name. Equal to the type's, as with a heavier name, letters scattered over a name would beat the whole word in a type. */
    private static final int NAME_WEIGHT = 2;
    /** The search weight of a stat's translated type. */
    private static final int TYPE_WEIGHT = 2;
    /** The search weight of a stat's ID, the lowest, as every vanilla ID contains "minecraft", in which "mine" matches as well as in "Times Mined". */
    private static final int ID_WEIGHT = 1;
    /** The search weight of the names of a stat's mods, equal to the ID's: a word in a stat's own name or type then hides the stats only their mod's name fits. */
    private static final int MOD_NAME_WEIGHT = 1;
    /** The share of the best score below which a match is not shown: such matches are mostly letters scattered over an ID. */
    private static final int MIN_PERCENT_OF_BEST = 70;

    /** The columns' stat IDs, in order; empty for a column that shows nothing. */
    private final List<String> columnStatIds;
    /** The index of the column the picker chooses a stat for, or {@link #NO_COLUMN}. */
    private final int editedColumnIndex;
    /** Each tab's items, blocks, mobs or general stats, by name. */
    private final Map<PickerTab, List<PickerObject>> objects = new EnumMap<>(PickerTab.class);
    /** What each tab shows for the current search, best first. */
    private final Map<PickerTab, List<Hit>> hits = new EnumMap<>(PickerTab.class);
    /** The headings the player opened or closed since the last search; the others follow the search. */
    private final Map<ObjectKey, Opening> openedByHand = new HashMap<>();
    /** Gives the name of a mod by its ID, or an empty text for Minecraft, for the rows' labels. */
    private final Function<String, String> modNameOf;
    /** Whether the search holds a word. */
    private boolean isSearching;

    /**
     * Creates the state: sorts the stats into items by translated name and folds their texts for the search, once, as the language cannot change while the picker is open.
     *
     * @param generalStats the stats of the General tab
     * @param objectStats the stats of the Items tab; each item's stats are shown in this order
     * @param mobStats the stats of the Mobs tab
     * @param columnStatIds the columns' stat IDs, in order; empty for a column that shows nothing
     * @param editedColumnIndex the index of the column to choose a stat for, or {@link #NO_COLUMN}
     * @param translate gives a stat's name or type in the game's language
     * @param modNameOf gives the name of a mod by its ID, or an empty text for Minecraft
     */
    public StatPickerState(List<StatColumn> generalStats, List<StatColumn> objectStats, List<StatColumn> mobStats, List<String> columnStatIds, int editedColumnIndex,
            Function<StatText, String> translate, Function<String, String> modNameOf) {
        this.columnStatIds = columnStatIds;
        this.editedColumnIndex = editedColumnIndex;
        this.objects.put(PickerTab.GENERAL, objectsOf(generalStats, true, translate, modNameOf));
        this.objects.put(PickerTab.ITEMS, objectsOf(objectStats, false, translate, modNameOf));
        this.objects.put(PickerTab.MOBS, objectsOf(mobStats, false, translate, modNameOf));
        this.modNameOf = modNameOf;
        search("");
    }

    /**
     * Searches all tabs, once for {@link #rows} and {@link #hitCount} of each, and forgets what the player opened and closed.
     *
     * @param query the text of the search field; without a word, every tab shows all it has
     */
    public void search(String query) {
        FuzzyQuery fuzzyQuery = FuzzyQuery.of(query);
        isSearching = !fuzzyQuery.isEmpty();
        openedByHand.clear();
        int bestOfAllTabs = FuzzyQuery.NO_MATCH;
        for (PickerTab tab : PickerTab.values()) {
            List<Hit> tabHits = new ArrayList<>();
            for (PickerObject object : objects.get(tab)) {
                int[] scores = FuzzyQuery.scores(object.entries(), fuzzyQuery, Entry::fields);
                Hit hit = new Hit(object, scores, Arrays.stream(scores).max().orElseThrow());
                tabHits.add(hit);
                bestOfAllTabs = Math.max(bestOfAllTabs, hit.best());
            }
            hits.put(tab, tabHits);
        }
        // NO_MATCH is negative, so it stays below the limit whatever the best score is, also when nothing matches
        int limit = bestOfAllTabs * MIN_PERCENT_OF_BEST;
        for (List<Hit> tabHits : hits.values()) {
            tabHits.removeIf(hit -> hit.best() * 100 < limit);
            // List.sort is stable, so equal scores stay sorted by name
            tabHits.sort(Comparator.comparingInt(hit -> -hit.best()));
        }
    }

    /**
     * The rows a tab shows for the current search.
     *
     * @param tab the tab
     * @return its rows, top down: a heading for each item with several stats, followed by the stats its opening shows, and one row for each other stat
     */
    public List<PickerRow> rows(PickerTab tab) {
        List<PickerRow> rows = new ArrayList<>();
        for (Hit hit : hits.get(tab)) {
            List<Entry> entries = hit.object().entries();
            if (entries.size() == 1) {
                // A row of its own: no heading above it
                rows.add(statRow(entries.getFirst().stat(), null));
                continue;
            }
            Opening opening = openingOf(hit);
            HeadingRow heading = headingRow(hit, opening);
            rows.add(heading);
            for (int i = 0; i < entries.size(); i++) {
                if (opening == Opening.ALL || opening == Opening.BEST_MATCHES && hit.scores()[i] == hit.best()) {
                    rows.add(statRow(entries.get(i).stat(), heading));
                }
            }
        }
        return rows;
    }

    /**
     * Opens or closes a heading until the next search. One that shows only some of its stats first shows all.
     *
     * @param heading the heading, as {@link #rows} gave it
     */
    public void toggle(HeadingRow heading) {
        openedByHand.put(new ObjectKey(heading.objectId(), heading.name()), heading.opening() == Opening.ALL ? Opening.CLOSED : Opening.ALL);
    }

    /**
     * The number of items, mobs or general stats the search finds in a tab, for its title. Their stats are not counted, so opening an item does not change it.
     *
     * @param tab the tab
     * @return the number; empty without a search, where the titles show none
     */
    public OptionalInt hitCount(PickerTab tab) {
        return isSearching ? OptionalInt.of(hits.get(tab).size()) : OptionalInt.empty();
    }

    /**
     * The tab to open the picker on.
     *
     * @return the tab with the edited column's stat; the General tab when the column is empty, its stat is unknown or there is no column
     */
    public PickerTab initialTab() {
        for (PickerTab tab : PickerTab.values()) {
            if (objects.get(tab).stream().anyMatch(this::holdsEditedStat)) {
                return tab;
            }
        }
        return PickerTab.GENERAL;
    }

    /**
     * Tells whether the picker chooses a stat for a column, so the screen offers to clear it.
     *
     * @return whether there is an edited column
     */
    public boolean hasColumn() {
        return editedColumnIndex != NO_COLUMN;
    }

    /**
     * Tells whether clearing the edited column would change it.
     *
     * @return whether there is an edited column and it shows a stat
     */
    public boolean canClear() {
        return !editedStatId().isEmpty();
    }

    /**
     * The stat the edited column shows.
     *
     * @return its ID; empty, which no stat's ID is, for an empty column and without one
     */
    private String editedStatId() {
        return hasColumn() ? columnStatIds.get(editedColumnIndex) : "";
    }

    /**
     * Tells whether the edited column shows one of an object's stats.
     *
     * @param object the object
     * @return whether one of its stats is the edited column's
     */
    private boolean holdsEditedStat(PickerObject object) {
        return object.entries().stream().anyMatch(entry -> entry.stat().statId().equals(editedStatId()));
    }

    /**
     * Decides which of an object's stats its heading shows.
     *
     * @param hit the object and its scores in the current search
     * @return what the player chose since the last search; else the best matches when the search fits some stats better than others, which it does when it names a type; else all for the edited
     * column's stat while nothing is searched; else none
     */
    private Opening openingOf(Hit hit) {
        Opening byHand = openedByHand.get(hit.object().key());
        if (byHand != null) {
            return byHand;
        }
        if (Arrays.stream(hit.scores()).anyMatch(score -> score != hit.best())) {
            return Opening.BEST_MATCHES;
        }
        return !isSearching && holdsEditedStat(hit.object()) ? Opening.ALL : Opening.CLOSED;
    }

    /**
     * Makes the heading of an object.
     *
     * @param hit an object with several stats, and their scores in the current search
     * @param opening which of them follow the heading
     * @return the heading, with the icon all its stats share, or none, the numbers of the other columns that show one of the stats, the bar for the stats it hides and the name of the object's mod
     */
    private HeadingRow headingRow(Hit hit, Opening opening) {
        PickerObject object = hit.object();
        List<StatColumn> stats = object.entries().stream().map(Entry::stat).toList();
        // Shared by all, or none: Minecraft's "Killed" has no icon, so one mod's mob stat with its own icon does not stand for every mob
        String first = stats.getFirst().iconItemId();
        String iconItemId = stats.stream().allMatch(stat -> Objects.equals(stat.iconItemId(), first)) ? first : null;
        List<Integer> columnNumbers = stats.stream().map(this::columnNumber).filter(number -> number != 0).sorted().toList();
        ColumnMark mark = ColumnMark.NONE;
        for (int i = 0; i < stats.size(); i++) {
            if (opening == Opening.CLOSED || opening == Opening.BEST_MATCHES && hit.scores()[i] != hit.best()) {
                StatColumn stat = stats.get(i);
                if (stat.statId().equals(editedStatId())) {
                    mark = ColumnMark.EDITED;
                    break;
                }
                else if (columnNumber(stat) != 0) {
                    mark = ColumnMark.OTHER;
                }
            }
        }
        return new HeadingRow(object.key().objectId(), object.key().name(), iconItemId, opening, columnNumbers, mark, modNameOf.apply(stats.getFirst().objectModId()));
    }

    /**
     * Makes the row of a stat.
     *
     * @param stat the stat
     * @param heading the heading above it that names its object, or {@code null} for a row of its own
     * @return the row, with the marks of the columns, drawing its icon unless the heading shows the same one
     */
    private StatRow statRow(StatColumn stat, @Nullable HeadingRow heading) {
        boolean shouldShowIcon = stat.hasIcon() && (heading == null || !stat.iconItemId().equals(heading.iconItemId()));
        String modId = heading == null && stat.modId().equals("minecraft") ? stat.objectModId() : stat.modId();
        return new StatRow(stat, heading != null, columnNumber(stat), stat.statId().equals(editedStatId()), shouldShowIcon, modNameOf.apply(modId));
    }

    /**
     * Finds the column besides the edited one that shows a stat.
     *
     * @param stat the stat
     * @return the column's number, from 1; 0 when no other column shows the stat, and always without an edited column
     */
    private int columnNumber(StatColumn stat) {
        int index = columnStatIds.indexOf(stat.statId());
        return hasColumn() && index != editedColumnIndex ? index + 1 : 0;
    }

    /**
     * Gathers stats into the objects they count, sorted by name.
     *
     * @param stats the stats of one tab
     * @param isGeneral whether they are the General tab's, where only equal whole IDs make one object: two mods' stats with the same path and name stay apart
     * @param translate gives a stat's name or type in the game's language
     * @param modNameOf gives the name of a mod by its ID, or an empty text for Minecraft
     * @return the objects by name, ignoring case; equal names keep the order of {@code stats}, as do an object's stats
     */
    private static List<PickerObject> objectsOf(List<StatColumn> stats, boolean isGeneral, Function<StatText, String> translate, Function<String, String> modNameOf) {
        Map<ObjectKey, List<StatColumn>> statsByObject = new LinkedHashMap<>();
        for (StatColumn stat : stats) {
            String objectId = isGeneral ? stat.statId() : stat.statId().substring(stat.statId().indexOf(':') + 1);
            statsByObject.computeIfAbsent(new ObjectKey(objectId, stat.name()), key -> new ArrayList<>()).add(stat);
        }
        List<PickerObject> sorted = new ArrayList<>();
        statsByObject.forEach((key, objectStats) -> {
            String name = translate.apply(key.name());
            sorted.add(new PickerObject(key, name, objectStats.stream().map(stat -> entryOf(stat, name, translate, modNameOf)).toList()));
        });
        sorted.sort(Comparator.comparing(PickerObject::name, String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }

    /**
     * Folds the texts a stat is found by.
     *
     * @param stat the stat
     * @param name its translated name
     * @param translate gives a stat's name or type in the game's language
     * @param modNameOf gives the name of a mod by its ID, or an empty text for Minecraft
     * @return the stat with its name, its type where it has one, its ID and the names of its type's and its object's mods, each with its weight
     */
    private static Entry entryOf(StatColumn stat, String name, Function<StatText, String> translate, Function<String, String> modNameOf) {
        if (stat.type() == null) {
            return new Entry(stat, SearchFields.of(List.of(name, stat.statId(), modNameOf.apply(stat.modId()), modNameOf.apply(stat.objectModId())),
                    List.of(NAME_WEIGHT, ID_WEIGHT, MOD_NAME_WEIGHT, MOD_NAME_WEIGHT)));
        }
        return new Entry(stat, SearchFields.of(List.of(name, translate.apply(stat.type()), stat.statId(), modNameOf.apply(stat.modId()), modNameOf.apply(stat.objectModId())),
                List.of(NAME_WEIGHT, TYPE_WEIGHT, ID_WEIGHT, MOD_NAME_WEIGHT, MOD_NAME_WEIGHT)));
    }

    /**
     * Tells two objects apart. The name alone is not enough, as a wall torch is a block of its own with the torch's name; nor is the ID, as the wheat block is named "Wheat Crops" and its item
     * "Wheat".
     *
     * @param objectId the part of the object's stat IDs after the colon; on the General tab the whole ID
     * @param name its name
     */
    private record ObjectKey(String objectId, StatText name) {}

    /**
     * A stat as the search sees it.
     *
     * @param stat the stat
     * @param fields its folded texts, with their weights
     */
    private record Entry(StatColumn stat, SearchFields fields) {}

    /**
     * What one or more stats count: an item, block or mob; a general stat is an object of its own.
     *
     * @param key what tells it apart from others
     * @param name its translated name
     * @param entries its stats, at least one
     */
    private record PickerObject(ObjectKey key, String name, List<Entry> entries) {}

    /**
     * An object in the current search.
     *
     * @param object the object
     * @param scores the score of each of its stats, in their order
     * @param best the highest of them
     */
    private record Hit(PickerObject object, int[] scores, int best) {}
}
