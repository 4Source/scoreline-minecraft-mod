package io.github.foursource.scoreline.client.ui.tabview;

import java.util.List;

/**
 * Everything {@link TabListLayout#compute(LayoutInput)} decides from: the screen, the server's header and footer, and the measured widths of every row. All sizes are in scaled GUI pixels.
 *
 * @param screenWidth the width of the GUI drawing area
 * @param screenHeight the height of the GUI drawing area
 * @param headerHeight the height of the server's header text above the list; 0 when the server sent none
 * @param footerHeight the height of the server's footer text below the list; 0 when the server sent none
 * @param showHeads whether rows start with the player's head; vanilla shows heads only on online-mode servers
 * @param rows one entry per listed player, in list order (already sorted)
 * @param headerWidths the width of each stat column's header name, in column order; empty when there are no stat columns (the server sent no hello)
 * @param objectiveHeaderWidth the width of the objective's heading, {@link ObjectiveCell#GAP} included; 0 when it has none
 * @param metrics the font-dependent widths the layout shrinks to
 * @param firstPlayer the index in {@code rows} of the first player to show; 0 until the list can be scrolled. Any value is allowed: the layout clamps it so the list stays full and returns the one it
 * used
 */
public record LayoutInput(int screenWidth, int screenHeight, int headerHeight, int footerHeight, boolean showHeads, List<RowWidths> rows, List<Integer> headerWidths, int objectiveHeaderWidth,
        LayoutMetrics metrics, int firstPlayer) {
    /** Copies {@code rows} and {@code headerWidths}, so later changes to the caller's lists cannot change the input. */
    public LayoutInput {
        rows = List.copyOf(rows);
        headerWidths = List.copyOf(headerWidths);
    }
}
