package io.github.foursource.scoreline.client.ui.tabview;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.StatValueFormatter;

/**
 * The texts of the stat cells, kept between frames: a value changes at most once per refresh interval, while making its text, formatting and measuring it, costs the same in every frame.
 * <p>
 * A text is made again when its value or its formatter changes, so a new response, another time format or other columns need no event. A change of the font does: then call {@link #clear()}. Plain
 * Java.
 */
final class StatCellTexts {
    /** One cell's text and what it was made from. */
    private record Cell(long value, StatValueFormatter formatter, MeasuredText<?> text) {}

    /** Each listed player's row. */
    private final Map<UUID, Row> rows = new HashMap<>();
    /** What made the texts; null until the first frame. */
    private @Nullable TabListTexts<?> maker;

    /**
     * Prepares a frame: forgets every text if something else made them, and the rows of players who are no longer listed.
     *
     * @param <T> the type of the texts the game draws
     * @param texts makes this frame's texts
     * @param players the players listed in this frame, each of whom then gets its {@link #row}
     */
    <T> void startFrame(TabListTexts<T> texts, List<PlayerEntry<T>> players) {
        if (maker != texts) {
            clear();
            maker = texts;
        }
        // Each listed player has a row after a frame, so as many rows as players are normally the same players, and nothing is collected. A player who took another's place in between costs the next
        // frame the cleanup
        if (rows.size() != players.size()) {
            Set<UUID> listed = new HashSet<>();
            for (PlayerEntry<T> player : players) {
                listed.add(player.id());
            }
            rows.keySet().retainAll(listed);
        }
    }

    /**
     * A player's row, the same one in every frame while the player is listed and the number of columns stays.
     *
     * @param player the player's UUID
     * @param columnCount how many columns are shown
     * @return the row; a new one without texts for a new player or another number of columns
     */
    Row row(UUID player, int columnCount) {
        Row row = rows.get(player);
        if (row == null || row.cells.length != columnCount) {
            row = new Row(columnCount);
            rows.put(player, row);
        }
        return row;
    }

    /** Forgets every text, so the next frame makes and measures them again. */
    void clear() {
        rows.clear();
    }

    /** The texts of one player's cells. */
    static final class Row {
        /** One per column; null for a cell that had no value yet. */
        private final @Nullable Cell[] cells;

        /**
         * Creates a row without texts.
         *
         * @param columnCount how many columns are shown
         */
        private Row(int columnCount) {
            cells = new Cell[columnCount];
        }

        /**
         * The text of one cell.
         *
         * @param <T> the type of the texts the game draws
         * @param column the column's index among the shown ones
         * @param value the cell's value
         * @param formatter how the column's values are written
         * @param texts makes this frame's texts, as given to {@link StatCellTexts#startFrame}
         * @return the kept text, or a new one if the value or the formatter changed
         */
        @SuppressWarnings("unchecked")
        <T> MeasuredText<T> text(int column, long value, StatValueFormatter formatter, TabListTexts<T> texts) {
            Cell cell = cells[column];
            if (cell == null || cell.value != value || cell.formatter != formatter) {
                cell = new Cell(value, formatter, texts.literal(formatter.format(value)));
                cells[column] = cell;
            }
            // Safe: startFrame dropped every text that another maker, so maybe of another type, made
            return (MeasuredText<T>) cell.text;
        }
    }
}
