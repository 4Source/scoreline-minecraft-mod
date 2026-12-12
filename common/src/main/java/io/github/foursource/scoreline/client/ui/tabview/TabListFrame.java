package io.github.foursource.scoreline.client.ui.tabview;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * One decided frame of the list: everything the painter needs, so it only draws.
 * <p>
 * {@link TabListState#decideFrame(FrameInput)} makes one per frame.
 *
 * @param <T> the type of the texts the game draws
 * @param screenWidth the width of the GUI drawing area, for centring the server's header and footer
 * @param layout where everything goes
 * @param scroll the one scroll every text that does not fit moves with, so they move in sync
 * @param rows every listed player, sorted; {@link #shownRows()} gives the ones on screen
 * @param headers one header per stat column, in column order; also for columns the layout left out
 * @param headerIcons one item ID per header, drawn before its text; empty text for a header without an icon
 * @param objectiveHeader the objective's heading, as the input gave it; drawn only when the layout {@link TabListLayout#hasObjectiveHeader() has one}
 * @param serverHeader the server's header lines, as the input gave them
 * @param serverFooter the server's footer lines, as the input gave them
 */
public record TabListFrame<T>(int screenWidth, TabListLayout layout, TextScroll scroll, List<FrameRow<T>> rows, List<MeasuredText<T>> headers, List<String> headerIcons,
        @Nullable MeasuredText<T> objectiveHeader, List<MeasuredText<T>> serverHeader, List<MeasuredText<T>> serverFooter) {

    /**
     * The rows on screen: {@code rowCount} of them from {@code firstPlayer} on. Shown row <i>r</i> is drawn at {@code layout.rowTop(r)}.
     *
     * @return a view of {@link #rows()}; empty when no player is listed
     */
    public List<FrameRow<T>> shownRows() {
        return rows.subList(layout.firstPlayer(), layout.firstPlayer() + layout.rowCount());
    }

    /**
     * The left edge of the dark background, shared by the server's header, the list and the server's footer.
     *
     * @return {@link TabListLayout#BACKGROUND_BORDER} left of the widest of them, centred on the screen; each half is rounded down on its own, as in vanilla
     */
    public int backgroundLeft() {
        return screenWidth() / 2 - contentWidth() / 2 - TabListLayout.BACKGROUND_BORDER;
    }

    /**
     * The right edge of the dark background, the counterpart of {@link #backgroundLeft()}.
     *
     * @return the first x right of the background
     */
    public int backgroundRight() {
        return screenWidth() / 2 + contentWidth() / 2 + TabListLayout.BACKGROUND_BORDER;
    }

    /**
     * The x of the scroll bar. It stands beside the background, in the screen's side margin, so the list keeps its width and no column is left out for the bar.
     *
     * @return one pixel right of the background; only meaningful when the layout {@link TabListLayout#hasScrollBar() has a scroll bar}
     */
    public int scrollBarLeft() {
        return backgroundRight() + 1;
    }

    /**
     * The one width the background is drawn for, so header, list and footer line up, as in vanilla.
     *
     * @return the widest of the slot and the server's header and footer lines, without the background's border
     */
    private int contentWidth() {
        int contentWidth = layout.slotWidth();
        for (MeasuredText<T> line : serverHeader()) {
            contentWidth = Math.max(contentWidth, line.width());
        }
        for (MeasuredText<T> line : serverFooter()) {
            contentWidth = Math.max(contentWidth, line.width());
        }
        return contentWidth;
    }
}
