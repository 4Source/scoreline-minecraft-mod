package io.github.foursource.scoreline.client.ui.tabview;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Where everything in the TAB list goes: how many rows, how wide each part of a slot is, where the list starts, and which players are shown.
 * <p>
 * Plain Java, so it can be tested with any number of players and on the narrowest screen without a running game. The view measures the texts, passes the widths in, and only draws what this decided.
 * Unlike vanilla's list, columns are never squeezed so that text overlaps, and nothing is drawn off the screen. There is one list; it never wraps into a second list beside the first, as vanilla's
 * does.
 * <p>
 * A <em>slot</em> is one player's entry in its row: head (if shown), name, objective, each stat column after a {@link #STAT_GAP}, then the ping icon. All sizes are in scaled GUI pixels.
 * <p>
 * The record holds only what {@link #compute} decided. Every other width and every position ({@link #slotWidth()}, {@link #nameLeft()}, {@link #rowTop(int)} …) is derived from it, so they cannot
 * disagree, and the view only adds the alignment of its own texts.
 *
 * @param rowCount how many rows the list has, each with one player; 0 without players. Row <i>r</i> shows player {@code firstPlayer + r}
 * @param showsHeads whether each slot starts with the player's head; false on offline-mode servers, whose skins are not known
 * @param nameWidth the width names are drawn in; a longer name scrolls
 * @param objectiveWidth the width of the objective; 0 without an objective. A number wider than this scrolls
 * @param statWidths the width of each stat column that is shown, from the left; columns left out because they did not fit are missing from the end
 * @param left the x of the slot's left edge; the list is centred on the screen, and its background reaches {@link #BACKGROUND_BORDER} further
 * @param top the y of the first player row, below the header row if there is one
 * @param headerRowTop the y of the header row with the headings, or −1 when there is no header row
 * @param hasObjectiveHeader whether the header row shows the objective's heading: it has one and the objective column has content
 * @param firstPlayer the index in {@code rows} of the first player shown, after clamping (see {@link #compute}); the view keeps it for the next frame
 * @param playerCount how many players are listed, shown or not
 */
public record TabListLayout(int rowCount, boolean showsHeads, int nameWidth, int objectiveWidth, List<Integer> statWidths, int left, int top, int headerRowTop, boolean hasObjectiveHeader,
        int firstPlayer, int playerCount) {
    /** Space above the list's background (or above the server header's background). With {@link #BACKGROUND_BORDER} the first row starts at y 10, as in vanilla. */
    public static final int TOP_MARGIN = 9;

    /** Height of one row: the game's font is 9 pixels per line. */
    public static final int ROW_HEIGHT = 9;

    /** Space left free beside the list's background across the screen's width, split between both sides. With {@link #BACKGROUND_BORDER} on each side, vanilla's 50. */
    public static final int SIDE_MARGIN = 48;

    /** The dark background reaches this far beyond the slot on each side and above the first row, as in vanilla. */
    public static final int BACKGROUND_BORDER = 1;

    /** Width of a player's head and the space after it: 8 + 1, as in vanilla. */
    public static final int HEAD_WIDTH = 9;

    /** Width of a stat header's icon and the space after it: 8 + 1. */
    public static final int HEADER_ICON_WIDTH = 9;

    /** Width at a slot's right end for the ping icon and the space before it, as in vanilla. */
    public static final int PING_WIDTH = 13;

    /** Width of the ping icon itself, as vanilla draws it. */
    public static final int PING_ICON_WIDTH = 10;

    /** Height of the ping icon, as vanilla draws it: one pixel less than a row. */
    public static final int PING_ICON_HEIGHT = 8;

    /** Width of the scroll bar, as in vanilla's scrolling lists. */
    public static final int SCROLL_BAR_WIDTH = 6;

    /** Least height of the scroll bar's handle, so it stays visible with very many players; one pixel less than a row, so it also fits the track of a single row. */
    public static final int MIN_SCROLLER_HEIGHT = 8;

    /** Space before each stat column: two spaces of the game's font, so headers that fill their columns still read as separate words. */
    public static final int STAT_GAP = 8;

    /** Most rows in the list, as in vanilla. */
    public static final int MAX_ROWS = 20;

    /** Copies {@code statWidths}, so the layout stays as computed even if the list it was built from changes. */
    public TabListLayout {
        statWidths = List.copyOf(statWidths);
    }

    /**
     * The width of the head and the space after it.
     *
     * @return {@link #HEAD_WIDTH} when {@link #showsHeads}, else {@code 0}
     */
    public int headWidth() {
        return showsHeads ? HEAD_WIDTH : 0;
    }

    /**
     * The width of one slot, the same in every row; for now also the width of the whole list without its background border.
     *
     * @return head, name, objective, every shown stat column with its gap, and ping, together
     */
    public int slotWidth() {
        return slotWidth(headWidth(), nameWidth, objectiveWidth, statWidths);
    }

    /**
     * The x where names start.
     *
     * @return right after the head, or {@link #left} without heads
     */
    public int nameLeft() {
        return left + headWidth();
    }

    /**
     * The x where the objective starts.
     *
     * @return right after the names' width
     */
    public int objectiveLeft() {
        return nameLeft() + nameWidth;
    }

    /**
     * The x where a stat column starts, after its {@link #STAT_GAP}. Values are right-aligned to {@code statLeft(column) + statWidths.get(column)}.
     *
     * @param column the column's index in {@link #statWidths}, from the left
     * @return the column's left edge
     * @throws IndexOutOfBoundsException if the column is not shown: negative, or left out because it did not fit
     */
    public int statLeft(int column) {
        Objects.checkIndex(column, statWidths.size());
        int x = objectiveLeft() + objectiveWidth + STAT_GAP;
        for (int i = 0; i < column; i++) {
            x += statWidths.get(i) + STAT_GAP;
        }
        return x;
    }

    /**
     * The x of the ping icon.
     *
     * @return in the slot's last {@link #PING_WIDTH} pixels, 2 after the part before it, as vanilla's {@code x + slotWidth - 11}
     */
    public int pingLeft() {
        return left + slotWidth() - PING_WIDTH + 2;
    }

    /**
     * The y of a row on screen. Rows count what is drawn, not players: row <i>r</i> shows player {@code firstPlayer + r}. Scrolling changes {@link #firstPlayer}, not this.
     *
     * @param row the row, from 0 for the first one below the header row
     * @return the row's top edge
     * @throws IndexOutOfBoundsException if the row is not in {@code 0 … rowCount - 1}
     */
    public int rowTop(int row) {
        Objects.checkIndex(row, rowCount);
        return top + row * ROW_HEIGHT;
    }

    /**
     * The y where the server's header starts, the counterpart of {@link #footerTop()}.
     *
     * @return {@link #TOP_MARGIN} + {@link #BACKGROUND_BORDER}, the same for every layout
     */
    public int headerTop() {
        return TOP_MARGIN + BACKGROUND_BORDER;
    }

    /**
     * The y where the server's footer starts.
     *
     * @return 1 pixel below the last row, as in vanilla
     */
    public int footerTop() {
        return top + rowsHeight() + 1;
    }

    /**
     * Whether the layout has a row for the headings; it has none when it kept no stat column and shows no objective heading.
     *
     * @return {@code true} unless {@code headerRowTop} is -1
     */
    public boolean hasHeaderRow() {
        return headerRowTop != -1;
    }

    /**
     * Whether the list has a scroll bar: only when not all players fit.
     *
     * @return {@code true} when more players are listed than there are rows
     */
    public boolean hasScrollBar() {
        return playerCount > rowCount;
    }

    /**
     * The y of the scroll bar's handle. It moves in step with {@link #firstPlayer}: at the track's top for the first player, and its bottom reaches the track's when the last player is shown. Only for
     * a layout that {@link #hasScrollBar() has a scroll bar}: without one no player is out of view, and the position would divide by zero.
     *
     * @return the handle's top edge, rounded down
     */
    public int scrollerTop() {
        return top + (rowsHeight() - scrollerHeight()) * firstPlayer / (playerCount - rowCount);
    }

    /**
     * The height of the scroll bar's handle: the track's share that the shown players are of all players. Only for a layout that {@link #hasScrollBar() has a scroll bar}.
     *
     * @return the height, rounded down, but at least {@link #MIN_SCROLLER_HEIGHT}
     */
    public int scrollerHeight() {
        return Math.max(MIN_SCROLLER_HEIGHT, rowsHeight() * rowCount / playerCount);
    }

    /**
     * The height of the player rows on screen together, from {@link #top} down, without the header row. The list's background ends below them, and the scroll bar's track is as high.
     *
     * @return {@link #rowCount} times {@link #ROW_HEIGHT}; 0 without players
     */
    public int rowsHeight() {
        return rowCount * ROW_HEIGHT;
    }

    /**
     * The widest the slot and the server's lines may be on a screen: {@link #compute} fits the slot into it, and the server's header and footer are wrapped to it.
     *
     * @param screenWidth the width of the GUI drawing area
     * @return the screen's width without {@link #SIDE_MARGIN} and the background's border on both sides
     */
    public static int availableWidth(int screenWidth) {
        return screenWidth - SIDE_MARGIN - 2 * BACKGROUND_BORDER;
    }

    /**
     * Decides the layout of the TAB list.
     * <h4>Terms</h4>
     * <ul>
     * <li><b>available</b> = {@code screenWidth - SIDE_MARGIN - 2 × BACKGROUND_BORDER}: how wide one slot may be.</li>
     * <li><b>fixed</b> = {@link #HEAD_WIDTH} (only when {@code showHeads}) + {@link #PING_WIDTH}: the part of a slot that never changes.</li>
     * <li><b>slot</b>({@code name, objective, stats}) = {@code fixed + name + objective}, plus {@code STAT_GAP + width} for each stat column kept. A slot <em>fits</em> when it is at most
     * <b>available</b>; exactly <b>available</b> fits.</li>
     * <li><b>stat columns</b>: as many as {@code headerWidths} has entries; 0 means none (no hello). Column <i>c</i> of a row is {@code valueWidths.get(c)}.</li>
     * <li><b>widest name</b>, <b>widest objective</b>, <b>widest value</b> of column <i>c</i>: the largest of that width over all {@code rows}, not only the shown ones; 0 when {@code rows} is
     * empty.</li>
     * <li><b>objective heading</b>: shown when {@code objectiveHeaderWidth > 0} and the widest objective is above 0, so a heading never makes an empty column.</li>
     * <li><b>players</b> = {@code rows.size()}: every listed player, shown or not.</li>
     * </ul>
     * <h4>1. Stat column widths</h4> Column <i>c</i>'s <b>value width</b> is {@code max(widest value, minStatWidth)}; its <b>normal width</b> is {@code max(value width, header width)}, so a header
     * that has room does not scroll; its <b>narrow width</b> is {@code max(widest value, narrowStatWidth)}. A header wider than the width its column gets scrolls. All columns start at their normal
     * width. Likewise the objective's <b>normal width</b> is {@code max(widest objective, objectiveHeaderWidth)} when its heading is shown, else the widest objective.
     * <h4>2. Fit one slot into the width</h4> Names start at the widest name, the objective at its normal width. While the slot does not fit, these run in order, and each stops as soon as it fits:
     * <ol type="a">
     * <li><b>Headers give way</b>: all stat columns go to their value width at once, and the objective to its widest objective. A scrolling header is expected, a scrolling name is not, so headers go
     * first.</li>
     * <li><b>Names shrink</b> to {@code available} minus the rest of the slot, but not below {@code min(widest name, minNameWidth)}. So names already narrower than {@code minNameWidth} never shrink,
     * and {@code minNameWidth} is a floor, not a minimum width. A name wider than the names' width scrolls.</li>
     * <li><b>Stat columns narrow</b>: all of them go to their narrow width at once.</li>
     * <li><b>Stat columns are left out</b>, one at a time from the right, until the slot fits or none is left.</li>
     * <li><b>The objective narrows</b> to {@code available - fixed - name}. This is never negative: the step is only reached with names at their floor, and head, the floor and ping fit even the
     * narrowest screen. Its values that are wider scroll. Hearts (90) always fit: head, the shortest name and ping take 70 of the narrowest screen's 270.</li>
     * </ol>
     * Names and the objective are never left out. Then <b>room left over is given back</b>, spare = {@code available - slot}, in the reverse order of the shrinking: each stat column still kept, from
     * the left, widens toward its value width, by {@code min(spare, max(0, value width - its width))}; then names widen by {@code min(spare, widest name - name)}; last the headings widen from the
     * left: first the objective toward its normal width, then each stat column toward its normal width, each by {@code min(spare, normal width - its width)}, so names get room before headings. When
     * nothing had to shrink, nothing changes here.
     * <h4>3. Most rows</h4> There is a <b>header row</b> when at least one column kept has a heading: when step 2 kept at least one stat column, or the objective heading is shown. The room is
     * {@code screenHeight - TOP_MARGIN - BACKGROUND_BORDER}, minus {@code headerHeight + 1} when {@code headerHeight > 0}, minus {@code footerHeight + 1} when {@code footerHeight > 0} (vanilla leaves
     * one pixel after each), minus {@link #ROW_HEIGHT} when there is a header row. <b>Most rows</b> = {@code room / ROW_HEIGHT}, rounded down, then at most {@link #MAX_ROWS} and at least 1 (also when
     * the room is 0 or negative).
     * <h4>4. Rows</h4> First <b>{@code firstPlayer} is clamped</b> to {@code 0 … max(0, rows.size() - most rows)}, so the list stays full: scrolling stops when the last player reaches the bottom row,
     * and a list that gets shorter while scrolled moves back up. Only this method knows most rows, so the view cannot clamp it; it keeps the returned {@code firstPlayer} for the next frame. Then
     * {@code rowCount = min(players, most rows)}, and every row shows a player. With more players than rows there is a {@link #hasScrollBar() scroll bar}; it stands beside the list, so it changes no
     * width here.
     * <h4>Position</h4> The list is centred: {@code left = (screenWidth - slotWidth()) / 2}, rounded down. The list starts at {@code TOP_MARGIN + BACKGROUND_BORDER}, plus {@code headerHeight + 1}
     * when there is a server header. With a header row, {@code headerRowTop} is that y and {@code top} is one {@link #ROW_HEIGHT} lower; without one, {@code headerRowTop} is −1 and {@code top} is
     * that y.
     * <p>
     * An empty {@code rows} list gives 0 rows and no scroll bar; the view then draws only the server's header and footer.
     *
     * @param input the screen, header and footer, and the measured widths of every row
     * @return the layout
     */
    public static TabListLayout compute(LayoutInput input) {
        int widestName = 0;
        int widestObjective = 0;

        // Widest name, objective and values over all rows, not only the shown ones, so widths do not jump while scrolling.
        final List<Integer> valueStatWidths = new ArrayList<>(Collections.nCopies(input.headerWidths().size(), input.metrics().minStatWidth()));
        final List<Integer> normalStatWidths = new ArrayList<>(Collections.nCopies(input.headerWidths().size(), input.metrics().minStatWidth()));
        final List<Integer> narrowStatWidths = new ArrayList<>(Collections.nCopies(input.headerWidths().size(), input.metrics().narrowStatWidth()));
        for (RowWidths row : input.rows()) {
            widestName = Math.max(widestName, row.nameWidth());
            widestObjective = Math.max(widestObjective, row.objectiveWidth());
            for (int column = 0; column < input.headerWidths().size(); column++) {
                final int valueWidth = row.valueWidths().get(column);
                valueStatWidths.set(column, Math.max(valueStatWidths.get(column), valueWidth));
                narrowStatWidths.set(column, Math.max(narrowStatWidths.get(column), valueWidth));
            }
        }
        for (int column = 0; column < input.headerWidths().size(); column++) {
            normalStatWidths.set(column, Math.max(valueStatWidths.get(column), input.headerWidths().get(column)));
        }
        boolean hasObjectiveHeader = input.objectiveHeaderWidth() > 0 && widestObjective > 0;
        final int normalObjectiveWidth = hasObjectiveHeader ? Math.max(widestObjective, input.objectiveHeaderWidth()) : widestObjective;

        // Shrink the slot until it fits; each step only runs while it still does not.
        final Slot slot = new Slot(availableWidth(input.screenWidth()), (input.showHeads() ? HEAD_WIDTH : 0), widestName, normalObjectiveWidth, new ArrayList<>(normalStatWidths));

        // Headers give way first: a scrolling header is expected, a scrolling name is not.
        if (!slot.fits()) {
            for (int i = 0; i < slot.statWidths.size(); i++) {
                slot.statWidths.set(i, valueStatWidths.get(i));
            }
            slot.objectiveWidth = widestObjective;
        }

        // Names first: long names are mostly rank prefixes, the stats are what the list is opened for.
        if (!slot.fits()) {
            slot.nameWidth = Math.max(Math.min(widestName, input.metrics().minNameWidth()), slot.nameWidth + slot.spare());
        }
        // All stat columns narrow together, so none is left out while another could still give room.
        if (!slot.fits()) {
            for (int i = 0; i < slot.statWidths.size(); i++) {
                slot.statWidths.set(i, narrowStatWidths.get(i));
            }
        }
        // Leave out stat columns from the right: the left ones are the player's first choices.
        while (!slot.fits() && !slot.statWidths.isEmpty()) {
            slot.statWidths.removeLast();
        }
        // Last, the objective takes what is left; its values scroll. Names and objective are never left out.
        // Never negative: names are at their floor here, and head, floor and ping fit even the narrowest screen.
        if (!slot.fits()) {
            slot.objectiveWidth += slot.spare();
        }

        // Give back the room left over in the reverse order: first stat columns toward their value width, from the left.
        // A column that never shrank is already wider than its value width, so it gains nothing here.
        for (int i = 0; i < slot.statWidths.size(); i++) {
            slot.statWidths.set(i, slot.statWidths.get(i) + Math.min(slot.spare(), Math.max(0, valueStatWidths.get(i) - slot.statWidths.get(i))));
        }

        // Then names, never wider than the widest name.
        slot.nameWidth = slot.nameWidth + Math.min(slot.spare(), widestName - slot.nameWidth);

        // Last, the headings toward their normal width, so those that fit need not scroll, from the left: the objective's, then the stat columns'.
        slot.objectiveWidth = slot.objectiveWidth + Math.min(slot.spare(), normalObjectiveWidth - slot.objectiveWidth);
        for (int i = 0; i < slot.statWidths.size(); i++) {
            slot.statWidths.set(i, slot.statWidths.get(i) + Math.min(slot.spare(), normalStatWidths.get(i) - slot.statWidths.get(i)));
        }

        // Rows that fit the height. The header row goes with the last stat column, or stays for the objective's heading.
        // The background's border sits above the first row. Vanilla leaves one pixel after the server's header and before its footer. At least one row, even on a screen too short for it.
        boolean hasHeaderRow = !slot.statWidths.isEmpty() || hasObjectiveHeader;
        final int listTop = TOP_MARGIN + BACKGROUND_BORDER + (input.headerHeight() > 0 ? input.headerHeight() + 1 : 0);
        final int room = input.screenHeight() - listTop - (input.footerHeight() > 0 ? input.footerHeight() + 1 : 0) - (hasHeaderRow ? ROW_HEIGHT : 0);
        final int mostRows = Math.max(Math.min(room / ROW_HEIGHT, MAX_ROWS), 1);

        final int playerCount = input.rows().size();
        // Keep the first player where the list stays full: scrolling stops at the bottom, and a list that got shorter moves back up.
        final int firstPlayer = Math.max(0, Math.min(input.firstPlayer(), Math.max(0, playerCount - mostRows)));
        final int rowCount = Math.min(playerCount, mostRows);

        // Position: centred like vanilla's list, below the server's header; the header row, if any, comes first.
        final int left = (input.screenWidth() - slot.width()) / 2;
        final int headerRowTop = hasHeaderRow ? listTop : -1;
        final int top = hasHeaderRow ? listTop + ROW_HEIGHT : listTop;

        return new TabListLayout(rowCount, input.showHeads(), slot.nameWidth, slot.objectiveWidth, slot.statWidths, left, top, headerRowTop, hasObjectiveHeader, firstPlayer, playerCount);
    }

    /** A slot's width from its parts: head, name, objective, {@link #STAT_GAP} and width of each stat column, ping. {@link Slot} and the record both sum through here, so they cannot differ. */
    private static int slotWidth(int headWidth, int nameWidth, int objectiveWidth, List<Integer> statWidths) {
        int width = headWidth + PING_WIDTH + nameWidth + objectiveWidth;
        for (int stat : statWidths) {
            width += STAT_GAP + stat;
        }
        return width;
    }

    /** The widths of one slot while {@link TabListLayout#compute} fits it into the width; the width is always summed from the parts, so it cannot go stale. */
    private static final class Slot {
        /** How wide the slot may be: {@code screenWidth - SIDE_MARGIN - 2 × BACKGROUND_BORDER}. */
        final int availableWidth;
        /** {@link TabListLayout#HEAD_WIDTH} when heads are shown, else 0; never changes while fitting. */
        final int headWidth;
        /** The width names are drawn in; starts at the widest name. */
        int nameWidth;
        /** The width of the objective; starts at the widest objective, 0 without one. */
        int objectiveWidth;
        /** The width of each stat column still kept, from the left; leaving a column out removes its entry. */
        final List<Integer> statWidths;

        /** A slot at its full width; {@code statWidths} must be a mutable list of its own, since leaving a column out removes from it. */
        Slot(int availableWidth, int headWidth, int nameWidth, int objectiveWidth, List<Integer> statWidths) {
            this.availableWidth = availableWidth;
            this.headWidth = headWidth;
            this.nameWidth = nameWidth;
            this.objectiveWidth = objectiveWidth;
            this.statWidths = statWidths;
        }

        /** The slot's width: head, ping, name and objective, plus {@link #STAT_GAP} and the width of each stat column kept. */
        int width() {
            return slotWidth(headWidth, nameWidth, objectiveWidth, statWidths);
        }

        /** Whether the slot is at most {@link #availableWidth} wide; exactly as wide fits. */
        boolean fits() {
            return width() <= availableWidth;
        }

        /** The room left: {@code available - width()}; negative while the slot is too wide, by as much as it must shrink. */
        int spare() {
            return availableWidth - width();
        }
    }
}
