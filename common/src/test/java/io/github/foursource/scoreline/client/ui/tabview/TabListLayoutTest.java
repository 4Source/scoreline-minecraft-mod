package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

public class TabListLayoutTest {
    /**
     * The test's input, starting from the defaults all tests share: screen 427 × 240, no header or footer, heads shown, names 40 px, objective 0, two stat columns with values 30 px and headers 40 px,
     * metrics 48 / 48 / 24. A slot is then {@code 9 + 40 + 0 + 2 × (8 + 48) + 13} = 174 px and the room holds 20 rows. A test changes only the fields its case is about.
     */
    private static final class Input {
        int screenWidth = 427;
        int screenHeight = 240;
        int headerHeight = 0;
        int footerHeight = 0;
        boolean showHeads = true;
        int players = 1;
        int nameWidth = 40;
        int objectiveWidth = 0;
        List<Integer> valueWidths = List.of(30, 30);
        List<Integer> headerWidths = List.of(40, 40);
        int objectiveHeaderWidth = 0;
        LayoutMetrics metrics = new LayoutMetrics(48, 48, 24);
        int firstPlayer = 0;
        /** Rows to use instead of {@link #players} copies of the same row, for cases where the players differ. */
        List<RowWidths> rows = null;

        /** The layout for these fields. */
        TabListLayout compute() {
            List<RowWidths> actualRows = rows != null ? rows : Collections.nCopies(players, new RowWidths(nameWidth, objectiveWidth, valueWidths));
            return TabListLayout.compute(new LayoutInput(screenWidth, screenHeight, headerHeight, footerHeight, showHeads, actualRows, headerWidths, objectiveHeaderWidth, metrics, firstPlayer));
        }
    }

    /** The layout for the defaults with the given number of players. */
    private static TabListLayout players(int players) {
        Input input = new Input();
        input.players = players;
        return input.compute();
    }

    /** The narrowest screen (320 wide, so a slot may be 270 px) with long names, an objective and four stat columns with the given values, as in T-254, T-255 and T-292. */
    private static Input narrowScreen(int nameWidth, int objectiveWidth, List<Integer> valueWidths) {
        Input input = new Input();
        input.screenWidth = 320;
        input.players = 3;
        input.nameWidth = nameWidth;
        input.objectiveWidth = objectiveWidth;
        input.valueWidths = valueWidths;
        input.headerWidths = Collections.nCopies(valueWidths.size(), 40);
        return input;
    }

    /**
     * Bug: starter: off-by-one in rows, or a gap or the ping width miscounted
     */
    @Test
    void t247_onePlayer() {
        TabListLayout layout = new Input().compute();

        assertAll(() -> assertEquals(1, layout.rowCount(), "rowCount"), () -> assertEquals(1, layout.playerCount(), "playerCount"), () -> assertFalse(layout.hasScrollBar(), "hasScrollBar"),
                () -> assertTrue(layout.showsHeads(), "showsHeads"), () -> assertEquals(9, layout.headWidth(), "headWidth"),
                () -> assertEquals(9 + 40 + 0 + 2 * (8 + 48) + 13, layout.slotWidth(), "slotWidth"), () -> assertEquals(10, layout.headerRowTop(), "headerRowTop"),
                () -> assertEquals(10 + 9, layout.top(), "top"));
    }

    /**
     * Bug: rows not {@code min(players, most rows)}, so the list has empty rows or runs past 20
     */
    @Test
    void t248_rowsUpToTwenty() {
        assertAll(() -> assertEquals(19, players(19).rowCount(), "19 players: rowCount"), () -> assertEquals(20, players(20).rowCount(), "20 players: rowCount"),
                () -> assertEquals(20, players(21).rowCount(), "21 players: rowCount"));
    }

    /**
     * Bug: rows ignore the screen height
     */
    @Test
    void t251_rowsFollowScreenHeight() {
        Input input = new Input();
        input.screenHeight = 120;
        input.players = 15;
        TabListLayout layout = input.compute();

        // Most rows: (120 - 10 - 9) / 9 = 11 of the 15 players
        assertAll(() -> assertEquals(11, layout.rowCount(), "rowCount"), () -> assertEquals(15, layout.playerCount(), "playerCount"), () -> assertTrue(layout.hasScrollBar(), "hasScrollBar"));
    }

    /**
     * Bug: header, footer or their 1-pixel gaps not taken from the room
     */
    @Test
    void t252_headerAndFooterTakeRoom() {
        // Most rows: (240 - 10 - (27 + 1) - (14 + 1) - 9) / 9 = 178 / 9 = 19, 2 px short of 20, so a missed 1-pixel gap gives 20.
        Input nineteen = new Input();
        nineteen.headerHeight = 27;
        nineteen.footerHeight = 14;
        nineteen.players = 19;
        TabListLayout one = nineteen.compute();
        Input twenty = new Input();
        twenty.headerHeight = 27;
        twenty.footerHeight = 14;
        twenty.players = 20;
        TabListLayout two = twenty.compute();

        assertAll(() -> assertEquals(19, one.rowCount(), "19 players: rowCount"), () -> assertFalse(one.hasScrollBar(), "19 players: hasScrollBar"),
                () -> assertEquals(19, two.rowCount(), "20 players: rowCount"), () -> assertTrue(two.hasScrollBar(), "20 players: hasScrollBar"));
    }

    /** The narrowest screen with two rows: one with a 40 px name and one with the given longest name, as in T-253. */
    private static TabListLayout longestName(int longestName) {
        Input input = new Input();
        input.screenWidth = 320;
        input.rows = List.of(new RowWidths(40, 0, List.of(30, 30)), new RowWidths(longestName, 0, List.of(30, 30)));
        return input.compute();
    }

    /**
     * Bug: name not shortened, shortened further than needed, or a slot of exactly the width shrunk
     */
    @Test
    void t253_longNameShrinksToFit() {
        // The slot may be 320 - 50 = 270 px wide; the rest of the slot takes 9 + 2 × (8 + 48) + 13 = 134.
        TabListLayout layout = longestName(400);

        assertAll(() -> assertEquals(270 - (9 + 2 * (8 + 48) + 13), layout.nameWidth(), "names 400: nameWidth"), () -> assertEquals(List.of(48, 48), layout.statWidths(), "names 400: statWidths"),
                () -> assertEquals(136, longestName(137).nameWidth(), "names 137: nameWidth"), () -> assertEquals(136, longestName(136).nameWidth(), "names 136: nameWidth"));
    }

    /**
     * Bug: columns dropped before narrowing, or freed room given to names before the stat columns
     */
    @Test
    void t254_statColumnsNarrowBeforeDropping() {
        TabListLayout layout = narrowScreen(400, 64, List.of(20, 20, 20, 20)).compute();

        // Names at 48: 9 + 48 + 64 + 4 × (8 + 48) + 13 = 358 > 270; narrowed to max(20, 24) = 24: 9 + 48 + 64 + 4 × 32 + 13 = 262 fits.
        // The 8 px left widen the first column back toward 48.
        assertAll(() -> assertEquals(List.of(24 + 8, 24, 24, 24), layout.statWidths(), "statWidths"), () -> assertEquals(48, layout.nameWidth(), "nameWidth"),
                () -> assertEquals(64, layout.objectiveWidth(), "objectiveWidth"));
    }

    /**
     * Bug: wrong side dropped, the slot still too wide, or freed room not given back to names
     */
    @Test
    void t255_statColumnsDroppedFromTheRight() {
        TabListLayout layout = narrowScreen(400, 80, List.of(60, 61, 62, 63)).compute();

        // Narrowing changes nothing; four columns need 428, three 357, two 287, one 9 + 48 + 80 + 68 + 13 = 218 <= 270. The values differ, so the test sees which column is kept.
        assertAll(() -> assertEquals(List.of(60), layout.statWidths(), "statWidths"), () -> assertEquals(48 + (270 - 218), layout.nameWidth(), "nameWidth"),
                () -> assertEquals(270, layout.slotWidth(), "slotWidth"));
    }

    /**
     * Bug: header row drawn on a server without the mod, or its row of room still taken
     */
    @Test
    void t256_noStatColumnsNoHeaderRow() {
        Input input = new Input();
        input.valueWidths = List.of();
        input.headerWidths = List.of();
        TabListLayout layout = input.compute();
        input.screenHeight = 118;
        input.players = 12;
        TabListLayout short12 = input.compute();

        assertAll(() -> assertEquals(-1, layout.headerRowTop(), "headerRowTop"), () -> assertEquals(10, layout.top(), "top"), () -> assertEquals(List.of(), layout.statWidths(), "statWidths"),
                () -> assertEquals((118 - 10) / 9, short12.rowCount(), "height 118, 12 players: rowCount"), () -> assertFalse(short12.hasScrollBar(), "height 118, 12 players: hasScrollBar"));
    }

    /**
     * Bug: division by zero rows
     */
    @Test
    void t257_noPlayers() {
        TabListLayout layout = players(0);

        assertAll(() -> assertEquals(0, layout.rowCount(), "rowCount"), () -> assertEquals(0, layout.playerCount(), "playerCount"), () -> assertFalse(layout.hasScrollBar(), "hasScrollBar"));
    }

    /**
     * Bug: 0 rows when the room is smaller than one row
     */
    @Test
    void t258_atLeastOneRow() {
        Input input = new Input();
        input.headerHeight = 215;
        input.players = 30;
        TabListLayout layout = input.compute();

        // Room: 240 - 10 - (215 + 1) - 9 = 5 px, less than one row; still 1 row, with the first of the 30 players
        assertAll(() -> assertEquals(1, layout.rowCount(), "rowCount"), () -> assertEquals(30, layout.playerCount(), "playerCount"), () -> assertTrue(layout.hasScrollBar(), "hasScrollBar"));
    }

    /**
     * Bug: first player ignored, or the list not kept full at its end
     */
    @Test
    void t259_startsAtFirstPlayer() {
        TabListLayout thirty = scrolledTo(30, 10);
        TabListLayout twentyFive = scrolledTo(25, 10);
        TabListLayout hundred = scrolledTo(100, 10);

        // Room for 20: the last 20 of 30 from the 11th on; with 25, the first player moves back to 25 - 20 = 5 so the list stays full.
        assertAll(() -> assertEquals(10, thirty.firstPlayer(), "30 players: firstPlayer"), () -> assertEquals(20, thirty.rowCount(), "30 players: rowCount"),
                () -> assertEquals(25 - 20, twentyFive.firstPlayer(), "25 players: firstPlayer"), () -> assertEquals(20, twentyFive.rowCount(), "25 players: rowCount"),
                () -> assertEquals(10, hundred.firstPlayer(), "100 players: firstPlayer"), () -> assertEquals(20, hundred.rowCount(), "100 players: rowCount"),
                () -> assertEquals(100, hundred.playerCount(), "100 players: playerCount"));
    }

    /**
     * Bug: a header scrolls although the screen has room for it
     */
    @Test
    void t260_headerWidensColumnWhenThereIsRoom() {
        Input input = new Input();
        input.headerWidths = List.of(70, 70);
        TabListLayout layout = input.compute();

        // 9 + 40 + 2 × (8 + 70) + 13 = 218 fits the 377 px easily, so the headers need not scroll.
        assertEquals(List.of(70, 70), layout.statWidths());
    }

    /**
     * Bug: list not centred
     */
    @Test
    void t283_listIsCentred() {
        assertEquals((427 - 174) / 2, players(1).left());
    }

    /**
     * Bug: head width counted on offline-mode servers, which draw no heads, so names start after an empty gap
     */
    @Test
    void t284_noHeadsNoHeadWidth() {
        Input input = new Input();
        input.showHeads = false;
        TabListLayout layout = input.compute();

        assertAll(() -> assertFalse(layout.showsHeads(), "showsHeads"), () -> assertEquals(0, layout.headWidth(), "headWidth"), () -> assertEquals(174 - 9, layout.slotWidth(), "slotWidth"),
                () -> assertEquals((427 - 165) / 2, layout.left(), "left"), () -> assertEquals(layout.left(), layout.nameLeft(), "nameLeft"));
    }

    /**
     * Bug: most rows rounded up
     */
    @Test
    void t286_rowsAtTheHeightBoundary() {
        Input elevenRows = new Input();
        elevenRows.players = 11;
        elevenRows.screenHeight = 10 + 9 + 11 * 9;
        Input tenRows = new Input();
        tenRows.players = 11;
        tenRows.screenHeight = 10 + 9 + 11 * 9 - 1;
        TabListLayout eleven = elevenRows.compute();
        TabListLayout ten = tenRows.compute();

        assertAll(() -> assertEquals(11, eleven.rowCount(), "height 118: rowCount"), () -> assertFalse(eleven.hasScrollBar(), "height 118: hasScrollBar"),
                () -> assertEquals(10, ten.rowCount(), "height 117: rowCount"), () -> assertTrue(ten.hasScrollBar(), "height 117: hasScrollBar"));
    }

    /**
     * Bug: widths taken from the first or last row instead of the widest
     */
    @Test
    void t288_widestOfAllRows() {
        Input input = new Input();
        input.rows = List.of(new RowWidths(40, 10, List.of(50, 20)), new RowWidths(30, 25, List.of(20, 60)));
        TabListLayout layout = input.compute();

        assertAll(() -> assertEquals(40, layout.nameWidth(), "nameWidth"), () -> assertEquals(25, layout.objectiveWidth(), "objectiveWidth"),
                () -> assertEquals(List.of(50, 60), layout.statWidths(), "statWidths"));
    }

    /**
     * Bug: the shrink floor used as a minimum width, or names grown past the widest name
     */
    @Test
    void t289_namesNeverWiderThanTheWidestName() {
        Input shortNames = new Input();
        shortNames.nameWidth = 20;

        assertAll(() -> assertEquals(20, shortNames.compute().nameWidth(), "names 20: nameWidth"),
                () -> assertEquals(70, narrowScreen(70, 80, List.of(60, 61, 62, 63)).compute().nameWidth(), "T-255 with names 70: nameWidth"));
    }

    /**
     * Bug: list drawn over the server's header
     */
    @Test
    void t290_listStartsBelowTheServerHeader() {
        Input input = new Input();
        input.headerHeight = 27;
        TabListLayout layout = input.compute();

        assertAll(() -> assertEquals(10 + 27 + 1, layout.headerRowTop(), "headerRowTop"), () -> assertEquals(10 + 27 + 1 + 9, layout.top(), "top"));
    }

    /**
     * Bug: slot wider than the screen when the objective alone is too wide, or a header row kept over no stat columns
     */
    @Test
    void t291_objectiveNarrowsLast() {
        Input input = new Input();
        input.screenWidth = 320;
        input.nameWidth = 400;
        input.objectiveWidth = 300;
        TabListLayout layout = input.compute();

        assertAll(() -> assertEquals(List.of(), layout.statWidths(), "statWidths"), () -> assertEquals(270 - (9 + 48 + 13), layout.objectiveWidth(), "objectiveWidth"),
                () -> assertEquals(48, layout.nameWidth(), "nameWidth"), () -> assertEquals(-1, layout.headerRowTop(), "headerRowTop"), () -> assertEquals(10, layout.top(), "top"));
    }

    /**
     * Bug: freed room given to names before the stat columns, or the stat columns left narrow
     */
    @Test
    void t292_freedRoomWidensStatColumnsFirst() {
        TabListLayout layout = narrowScreen(400, 137, List.of(20, 20, 20, 20)).compute();

        // Two narrow columns need 9 + 48 + 137 + 2 × 32 + 13 = 271 > 270, one needs 239. Of the 31 px left, the column takes 24 back to 48 and names the other 7.
        assertAll(() -> assertEquals(List.of(48), layout.statWidths(), "statWidths"), () -> assertEquals(48 + (31 - 24), layout.nameWidth(), "nameWidth"));
    }

    /** The layout for the defaults with the given number of players, asked to start at {@code firstPlayer}, as in T-293. */
    private static TabListLayout scrolledTo(int players, int firstPlayer) {
        Input input = new Input();
        input.players = players;
        input.firstPlayer = firstPlayer;
        return input.compute();
    }

    /**
     * Bug: {@code firstPlayer} not clamped, clamped off by one, or the upper bound negative when the list is shorter than the rows
     */
    @Test
    void t293_firstPlayerIsClamped() {
        // Room for 20 rows: with 30 players the list is full from 0 to 30 - 20 = 10; with 10 players only 0 keeps it full.
        assertAll(() -> assertEquals(0, scrolledTo(30, -1).firstPlayer(), "30 players, first -1"), () -> assertEquals(30 - 20, scrolledTo(30, 11).firstPlayer(), "30 players, first 11"),
                () -> assertEquals(0, scrolledTo(10, 3).firstPlayer(), "10 players, first 3"));
    }

    /**
     * Bug: a slot of exactly the width after narrowing counted as too wide, so a column is left out
     */
    @Test
    void t294_exactFitAfterNarrowingKeepsAllColumns() {
        // Narrowed to 24: 9 + 48 + 72 + 4 × (8 + 24) + 13 = 270, exactly the width.
        assertEquals(List.of(24, 24, 24, 24), narrowScreen(400, 72, List.of(20, 20, 20, 20)).compute().statWidths());
    }

    /**
     * Bug: a part's x off: the head counted twice, the objective or a {@code STAT_GAP} missed or counted twice, a column moved by its own width instead of the one before, or the ping icon off by the
     * 2 pixels before it
     */
    @Test
    void t297_positionsOfTheSlotsParts() {
        Input input = new Input();
        input.objectiveWidth = 20;
        input.valueWidths = List.of(50, 30);
        TabListLayout layout = input.compute();

        // Columns of different widths and an objective, so each missed or swapped part moves at least one x.
        // Slot: 9 + 40 + 20 + (8 + 50) + (8 + 48) + 13 = 196; left: (427 - 196) / 2 = 115.
        assertAll(() -> assertEquals(List.of(50, 48), layout.statWidths(), "statWidths"), () -> assertEquals(196, layout.slotWidth(), "slotWidth"), () -> assertEquals(115, layout.left(), "left"),
                () -> assertEquals(115 + 9, layout.nameLeft(), "nameLeft"), () -> assertEquals(124 + 40, layout.objectiveLeft(), "objectiveLeft"),
                () -> assertEquals(164 + 20 + 8, layout.statLeft(0), "statLeft(0)"), () -> assertEquals(192 + 50 + 8, layout.statLeft(1), "statLeft(1)"),
                () -> assertEquals(115 + 196 - 11, layout.pingLeft(), "pingLeft"));
    }

    /**
     * Bug: the view drawing a column the layout left out, over the ping icon
     */
    @Test
    void t298_statLeftOnlyForShownColumns() {
        TabListLayout two = new Input().compute();
        // T-255's layout keeps only the leftmost of four columns.
        TabListLayout one = narrowScreen(400, 80, List.of(60, 61, 62, 63)).compute();

        assertAll(() -> assertThrows(IndexOutOfBoundsException.class, () -> two.statLeft(-1), "two columns: statLeft(-1)"),
                () -> assertThrows(IndexOutOfBoundsException.class, () -> two.statLeft(2), "two columns: statLeft(2)"),
                () -> assertThrows(IndexOutOfBoundsException.class, () -> one.statLeft(1), "one column kept: statLeft(1)"));
    }

    /**
     * Bug: rows off by one, a row below the list accepted, or the footer drawn over the last row
     */
    @Test
    void t299_rowAndFooterPositions() {
        TabListLayout layout = players(21);

        // 20 rows below the header row, so top is 10 + 9 = 19; the last row is row 19.
        assertAll(() -> assertEquals(19, layout.rowTop(0), "rowTop(0)"), () -> assertEquals(19 + 19 * 9, layout.rowTop(19), "rowTop(19)"),
                () -> assertEquals(19 + 20 * 9 + 1, layout.footerTop(), "footerTop"), () -> assertThrows(IndexOutOfBoundsException.class, () -> layout.rowTop(-1), "rowTop(-1)"),
                () -> assertThrows(IndexOutOfBoundsException.class, () -> layout.rowTop(20), "rowTop(20)"));
    }

    /** The narrowest screen with names of the given width and two columns whose headers (70 px) are wider than their values (30 px), as in T-300. */
    private static TabListLayout wideHeaders(int nameWidth) {
        Input input = new Input();
        input.screenWidth = 320;
        input.nameWidth = nameWidth;
        input.headerWidths = List.of(70, 70);
        return input.compute();
    }

    /**
     * Bug: headers kept while names shrink, or the room left after the names not given to the headers, or given from the right
     */
    @Test
    void t300_headersGiveWayBeforeNames() {
        TabListLayout longNames = wideHeaders(400);
        TabListLayout shortNames = wideHeaders(120);

        // Long names: the headers give way first, then names shrink to 270 - (9 + 2 × (8 + 48) + 13) = 136.
        // Short names fit at the value width: 9 + 120 + 2 × (8 + 48) + 13 = 254; the 16 px left widen the headers from the left.
        assertAll(() -> assertEquals(136, longNames.nameWidth(), "names 400: nameWidth"), () -> assertEquals(List.of(48, 48), longNames.statWidths(), "names 400: statWidths"),
                () -> assertEquals(120, shortNames.nameWidth(), "names 120: nameWidth"), () -> assertEquals(List.of(48 + 16, 48), shortNames.statWidths(), "names 120: statWidths"));
    }

    /** The defaults with a 20 px objective whose heading is {@code objectiveHeaderWidth} wide, as in T-338. */
    private static TabListLayout objectiveHeading(int objectiveHeaderWidth) {
        Input input = new Input();
        input.objectiveWidth = 20;
        input.objectiveHeaderWidth = objectiveHeaderWidth;
        return input.compute();
    }

    /**
     * Bug: the heading not widening the column, or narrowing it
     */
    @Test
    void t338_objectiveHeadingWidensColumn() {
        TabListLayout wide = objectiveHeading(31);
        TabListLayout narrow = objectiveHeading(15);

        assertAll(() -> assertEquals(31, wide.objectiveWidth(), "heading 31: objectiveWidth"), () -> assertTrue(wide.hasObjectiveHeader(), "heading 31: hasObjectiveHeader"),
                () -> assertEquals(20, narrow.objectiveWidth(), "heading 15: objectiveWidth"));
    }

    /** 12 players without stat columns, objective {@code objectiveWidth} px with a heading {@code objectiveHeaderWidth} px, on a screen {@code screenHeight} high, as in T-339. */
    private static TabListLayout withoutStatColumns(int objectiveWidth, int objectiveHeaderWidth, int screenHeight) {
        Input input = new Input();
        input.players = 12;
        input.valueWidths = List.of();
        input.headerWidths = List.of();
        input.objectiveWidth = objectiveWidth;
        input.objectiveHeaderWidth = objectiveHeaderWidth;
        input.screenHeight = screenHeight;
        return input.compute();
    }

    /**
     * Bug: an empty column with a heading, a header row only for stat columns, or a header row without its height
     */
    @Test
    void t339_objectiveHeadingNeedsContent() {
        TabListLayout empty = withoutStatColumns(0, 31, 240);
        TabListLayout heading = withoutStatColumns(20, 31, 240);
        TabListLayout noHeading = withoutStatColumns(20, 0, 240);

        assertAll(() -> assertEquals(0, empty.objectiveWidth(), "objective 0: objectiveWidth"), () -> assertFalse(empty.hasObjectiveHeader(), "objective 0: hasObjectiveHeader"),
                () -> assertEquals(-1, empty.headerRowTop(), "objective 0: headerRowTop"), () -> assertTrue(heading.hasObjectiveHeader(), "objective 20: hasObjectiveHeader"),
                () -> assertEquals(10, heading.headerRowTop(), "objective 20: headerRowTop"), () -> assertEquals(10 + 9, heading.top(), "objective 20: top"),
                () -> assertFalse(noHeading.hasObjectiveHeader(), "heading 0: hasObjectiveHeader"), () -> assertEquals(-1, noHeading.headerRowTop(), "heading 0: headerRowTop"),
                () -> assertEquals((100 - 10 - 9) / 9, withoutStatColumns(20, 31, 100).rowCount(), "height 100 with the heading: rowCount"),
                () -> assertEquals((100 - 10) / 9, withoutStatColumns(20, 0, 100).rowCount(), "height 100 without a heading: rowCount"));
    }

    /** The narrowest screen with names of the given width, a 20 px objective with a 61 px heading, and two columns whose headers (70 px) are wider than their values (30 px), as in T-340. */
    private static TabListLayout wideObjectiveHeading(int nameWidth) {
        Input input = new Input();
        input.screenWidth = 320;
        input.nameWidth = nameWidth;
        input.objectiveWidth = 20;
        input.objectiveHeaderWidth = 61;
        input.headerWidths = List.of(70, 70);
        return input.compute();
    }

    /**
     * Bug: the objective's heading kept while names shrink, or not given the room left over
     */
    @Test
    void t340_objectiveHeadingGivesWayBeforeNames() {
        TabListLayout shortNames = wideObjectiveHeading(100);
        TabListLayout longNames = wideObjectiveHeading(120);

        // Short names: after the headings give way 9 + 100 + 20 + 2 × (8 + 48) + 13 = 254, so the objective gets the 16 px left.
        // Long names: 9 + 120 + 20 + 112 + 13 = 274, so names shrink by 4 and nothing is left over.
        assertAll(() -> assertEquals(20 + (270 - 254), shortNames.objectiveWidth(), "names 100: objectiveWidth"), () -> assertEquals(List.of(48, 48), shortNames.statWidths(), "names 100: statWidths"),
                () -> assertEquals(120 - (274 - 270), longNames.nameWidth(), "names 120: nameWidth"), () -> assertEquals(20, longNames.objectiveWidth(), "names 120: objectiveWidth"));
    }

    /**
     * Bug: stat headings widened before the objective's, which is further left
     */
    @Test
    void t341_objectiveHeadingWidensBeforeStatHeadings() {
        TabListLayout layout = wideObjectiveHeading(60);

        // The whole heading, then the rest 270 - (9 + 60 + 61 + 112 + 13) = 15 to the first stat column.
        assertAll(() -> assertEquals(61, layout.objectiveWidth(), "objectiveWidth"), () -> assertEquals(List.of(48 + 15, 48), layout.statWidths(), "statWidths"));
    }

    /**
     * Bug: the objective's heading given room before the names
     */
    @Test
    void t346_namesWidenBeforeObjectiveHeading() {
        Input input = new Input();
        input.screenWidth = 320;
        input.nameWidth = 500;
        input.objectiveWidth = 20;
        input.objectiveHeaderWidth = 61;
        input.valueWidths = List.of(100, 100, 100, 100);
        input.headerWidths = List.of(70, 70, 70, 70);
        TabListLayout layout = input.compute();

        // Names shrink to 48, columns are left out until 9 + 48 + 20 + 108 + 13 = 198 fits; the 72 px left go to the names.
        assertAll(() -> assertEquals(List.of(100), layout.statWidths(), "statWidths"), () -> assertEquals(48 + (270 - 198), layout.nameWidth(), "nameWidth"),
                () -> assertEquals(20, layout.objectiveWidth(), "objectiveWidth"));
    }

    /**
     * Bug: a row kept for "+N more", or a bar shown when everyone fits
     */
    @Test
    void t502_scrollBarOnlyWhenPlayersOverflow() {
        TabListLayout twenty = players(20);
        TabListLayout twentyOne = players(21);

        assertAll(() -> assertEquals(20, twenty.rowCount(), "20 players: rowCount"), () -> assertEquals(20, twenty.playerCount(), "20 players: playerCount"),
                () -> assertFalse(twenty.hasScrollBar(), "20 players: hasScrollBar"), () -> assertEquals(20, twentyOne.rowCount(), "21 players: rowCount"),
                () -> assertEquals(21, twentyOne.playerCount(), "21 players: playerCount"), () -> assertTrue(twentyOne.hasScrollBar(), "21 players: hasScrollBar"));
    }

    /**
     * Bug: scrolling past the last player, which leaves empty rows
     */
    @Test
    void t503_scrollingStopsAtBothEnds() {
        assertAll(() -> assertEquals(30, scrolledTo(50, 30).firstPlayer(), "first 30"), () -> assertEquals(30, scrolledTo(50, 31).firstPlayer(), "first 31"),
                () -> assertEquals(0, scrolledTo(50, -1).firstPlayer(), "first -1"), () -> assertEquals(20, scrolledTo(50, 31).rowCount(), "first 31: rowCount"));
    }

    /**
     * Bug: the handle off the track's end at the bottom, or not moving in step with the list
     */
    @Test
    void t504_scrollerFollowsFirstPlayer() {
        TabListLayout start = scrolledTo(50, 0);
        TabListLayout end = scrolledTo(50, 30);

        // The track is 20 × 9 = 180 px high, so the handle has 180 - 72 = 108 px to move over 30 steps.
        assertAll(() -> assertEquals(180 * 20 / 50, start.scrollerHeight(), "height at the start"), () -> assertEquals(72, end.scrollerHeight(), "height at the end"),
                () -> assertEquals(start.top(), start.scrollerTop(), "top at 0"), () -> assertEquals(end.top() + 180 - 72, end.scrollerTop(), "top at 30"),
                () -> assertEquals(start.top() + 54, scrolledTo(50, 15).scrollerTop(), "top at 15, halfway"),
                // 108 / 30 = 3.6
                () -> assertEquals(start.top() + 3, scrolledTo(50, 1).scrollerTop(), "top at 1, rounded down"));
    }

    /**
     * Bug: a handle too small to see, or taller than its track
     */
    @Test
    void t505_scrollerHeightHasAMinimum() {
        TabListLayout thousand = scrolledTo(1_000, 980);
        // Room for a single row, as in T-258
        Input oneRow = new Input();
        oneRow.headerHeight = 215;
        oneRow.players = 2;
        oneRow.firstPlayer = 1;
        TabListLayout two = oneRow.compute();

        // 180 × 20 / 1000 = 3 and 9 × 1 / 2 = 4, both below the minimum of 8
        assertAll(() -> assertEquals(8, thousand.scrollerHeight(), "1000 players: height"), () -> assertEquals(thousand.top() + 180 - 8, thousand.scrollerTop(), "1000 players: top at the end"),
                () -> assertEquals(1, two.rowCount(), "2 players: rowCount"), () -> assertEquals(8, two.scrollerHeight(), "2 players: height"),
                () -> assertEquals(two.top() + 9 - 8, two.scrollerTop(), "2 players: top at the end"));
    }
}
