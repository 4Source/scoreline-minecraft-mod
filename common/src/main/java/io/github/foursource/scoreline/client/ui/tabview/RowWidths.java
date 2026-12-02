package io.github.foursource.scoreline.client.ui.tabview;

import java.util.List;

/**
 * The measured widths in pixels of one player's row, as the view would draw it without any shortening.
 *
 * @param nameWidth the width of the player's display name
 * @param objectiveWidth the width of the scoreboard objective's value; 0 without an objective in the list slot; vanilla's fixed 90 for hearts
 * @param valueWidths the width of each stat value as formatted, in column order; one entry per stat column, so the same size as {@link LayoutInput#headerWidths()}
 */
public record RowWidths(int nameWidth, int objectiveWidth, List<Integer> valueWidths) {
    /** Copies {@code valueWidths}, so later changes to the caller's list cannot change the row. */
    public RowWidths {
        valueWidths = List.copyOf(valueWidths);
    }
}
