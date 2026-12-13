package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

public class TabListPainterTest {
    private static final UUID A = new UUID(0, 1);

    /** Vanilla's colors and Scoreline's grey, written out so a wrong constant shows up here. */
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SPECTATOR = 0x90FFFFFF;
    private static final int GREY = 0xFFAAAAAA;
    private static final int LIST_BACKGROUND = 0x80000000;
    private static final int ROW_BACKGROUND = 0x20FFFFFF;

    private static final int SCREEN_WIDTH = 427;

    /** The painter's texts: a wrong key draws the bare key instead of these formats. */
    private static final FakeTexts TEXTS = new FakeTexts().withFormat(TabListPainter.HEALTH_KEY, "health %s");

    // The calls the recording canvas keeps, one record per canvas method, so a test compares whole calls

    record Fill(int left, int top, int right, int bottom, int color) {}

    record Line(int left, int right, int y, int color) {}

    record Text(String text, int x, int y, int color) {}

    record Sprite(ListSprite sprite, int x, int y, int width, int height) {}

    record Head(UUID player, int x, int y) {}

    record Item(String itemId, int x, int y) {}

    record Scissor(int left, int top, int right, int bottom) {}

    record NoScissor() {}

    record Layer() {}

    /** A canvas that keeps every drawing call in order. */
    private static final class RecordingCanvas implements TabListCanvas<String> {
        final List<Object> calls = new ArrayList<>();

        @Override
        public void fill(int left, int top, int right, int bottom, int color) {
            calls.add(new Fill(left, top, right, bottom, color));
        }

        @Override
        public void horizontalLine(int left, int right, int y, int color) {
            calls.add(new Line(left, right, y, color));
        }

        @Override
        public void text(String text, int x, int y, int color) {
            calls.add(new Text(text, x, y, color));
        }

        @Override
        public void drawSprite(ListSprite sprite, int x, int y, int width, int height) {
            calls.add(new Sprite(sprite, x, y, width, height));
        }

        @Override
        public void drawHead(UUID player, int x, int y) {
            calls.add(new Head(player, x, y));
        }

        @Override
        public void drawItem(String itemId, int x, int y) {
            calls.add(new Item(itemId, x, y));
        }

        @Override
        public void enableScissor(int left, int top, int right, int bottom) {
            calls.add(new Scissor(left, top, right, bottom));
        }

        @Override
        public void disableScissor() {
            calls.add(new NoScissor());
        }

        @Override
        public void startLayer() {
            calls.add(new Layer());
        }
    }

    /** The test table's layout; a test changes the fields it needs before {@link #build()}. */
    private static final class Layout {
        int rowCount = 1;
        boolean showsHeads = true;
        int nameWidth = 40;
        int objectiveWidth = 21;
        List<Integer> statWidths = List.of(30, 20);
        int left = 100;
        int top = 20;
        int headerRowTop = 11;
        boolean hasObjectiveHeader = false;
        int firstPlayer = 0;
        int playerCount = 1;

        TabListLayout build() {
            return new TabListLayout(rowCount, showsHeads, nameWidth, objectiveWidth, statWidths, left, top, headerRowTop, hasObjectiveHeader, firstPlayer, playerCount);
        }
    }

    /** A frame around a layout, with one row of the default player, no server texts and vanilla's colours. */
    private static final class Frame {
        TabListLayout layout = new Layout().build();
        int maxOverflow = 0;
        long nowMillis = 0;
        List<FrameRow<String>> rows = List.of(row(false, text("alex"), ObjectiveCell.empty()));
        List<MeasuredText<String>> headers = List.of(text("Play Time"), text("Deaths"));
        /** One per header: the item ID of its icon, or {@code ""} without one. */
        List<String> headerIcons = List.of("", "");
        MeasuredText<String> objectiveHeader = null;
        List<MeasuredText<String>> serverHeader = List.of();
        List<MeasuredText<String>> serverFooter = List.of();
        TabListColors colors = new TabListColors(TabListColors.DEFAULT_ROW_BACKGROUND);

        List<Object> paint() {
            RecordingCanvas canvas = new RecordingCanvas();
            TabListPainter.paint(new TabListFrame<>(SCREEN_WIDTH, layout, new TextScroll(maxOverflow, nowMillis), rows, headers, headerIcons, objectiveHeader, serverHeader, serverFooter), colors,
                    TEXTS, canvas);
            return canvas.calls;
        }
    }

    /** A text that is as wide as it is long, as {@link FakeTexts} measures. */
    private static MeasuredText<String> text(String text) {
        return new MeasuredText<>(text, text.length());
    }

    /** A text {@code width} px wide. */
    private static MeasuredText<String> wide(char c, int width) {
        return text(String.valueOf(c).repeat(width));
    }

    /** A row of player A with ping {@code PING_5} and the stat values "abcde" (5 px) and "abc" (3 px). */
    private static FrameRow<String> row(boolean isSpectator, MeasuredText<String> name, ObjectiveCell<String> objective) {
        return new FrameRow<>(A, name, isSpectator, objective, List.of(text("abcde"), text("abc")), ListSprite.PING_5);
    }

    /** A row of the default player with a score. */
    private static FrameRow<String> scoreRow(MeasuredText<String> score, int leadWidth) {
        return row(false, text("alex"), new ObjectiveCell.Score<>(score, leadWidth));
    }

    /** A row of the default player with hearts. */
    private static FrameRow<String> heartsRow(int health, int displayedHealth, boolean isBlinking) {
        return row(false, text("alex"), new ObjectiveCell.Hearts<>(health, displayedHealth, isBlinking));
    }

    /** {@code count} rows of the default player. */
    private static List<FrameRow<String>> manyRows(int count) {
        return Collections.nCopies(count, row(false, text("alex"), ObjectiveCell.empty()));
    }

    /** The background's left and right for content {@code width} px wide, centred on the screen as in vanilla. */
    private static int backgroundLeft(int width) {
        return SCREEN_WIDTH / 2 - width / 2 - TabListLayout.BACKGROUND_BORDER;
    }

    private static int backgroundRight(int width) {
        return SCREEN_WIDTH / 2 + width / 2 + TabListLayout.BACKGROUND_BORDER;
    }

    /** The calls of the given type, in drawing order. */
    private static <C> List<C> callsOf(List<Object> calls, Class<C> type) {
        return calls.stream().filter(type::isInstance).map(type::cast).toList();
    }

    /** The sprites drawn in a row other than its ping icon, in drawing order. */
    private static List<Sprite> heartSprites(List<Object> calls) {
        return callsOf(calls, Sprite.class).stream().filter(s -> s.sprite() != ListSprite.PING_5).toList();
    }

    /** The calls drawn in the objective's column of a row at y 20: a scissor at its left, or a text starting inside it. */
    private static List<Object> objectiveColumnCalls(List<Object> calls, TabListLayout layout) {
        int left = layout.objectiveLeft();
        int right = layout.objectiveLeft() + layout.objectiveWidth();
        return calls.stream().filter(c -> c instanceof Scissor s && s.left() == left || c instanceof Text t && t.y() == 20 && t.x() >= left && t.x() < right).toList();
    }

    /**
     * Bug: a part missing, drawn out of order (background over the text), at a position of its own instead of the layout's, a colour swapped, or a head drawn without heads
     */
    @Test
    void t323_onePlayerInDrawingOrder() {
        Frame frame = new Frame();
        TabListLayout layout = frame.layout;
        int slot = layout.slotWidth();

        List<Object> expected = List.of(
                // The list's background, from a border pixel above the header row to the bottom of the last row
                new Fill(backgroundLeft(slot), 11 - 1, backgroundRight(slot), 20 + 9, LIST_BACKGROUND),
                // The header row
                new Text("Play Time", layout.statLeft(0), 11, GREY), new Text("Deaths", layout.statLeft(1), 11, GREY),
                // The row
                new Fill(100, 20, 100 + slot, 28, ROW_BACKGROUND), new Layer(), new Head(A, 100, 20), new Text("alex", layout.nameLeft(), 20, WHITE),
                new Text("abcde", layout.statLeft(0) + 30 - 5, 20, WHITE), new Text("abc", layout.statLeft(1) + 20 - 3, 20, WHITE), new Sprite(ListSprite.PING_5, layout.pingLeft(), 20, 10, 8));
        assertEquals(expected, frame.paint());

        Frame withoutHeads = new Frame();
        Layout headless = new Layout();
        headless.showsHeads = false;
        withoutHeads.layout = headless.build();
        List<Object> calls = withoutHeads.paint();
        assertAll(() -> assertEquals(List.of(), callsOf(calls, Head.class), "no head"), () -> assertEquals(100, withoutHeads.layout.nameLeft(), "name at left"),
                () -> assertTrue(calls.contains(new Text("alex", withoutHeads.layout.nameLeft(), 20, WHITE)), "name drawn at nameLeft"));
    }

    /**
     * Bug: a background narrower than the server's text, lines on top of each other, the footer inside the list, or lines wrapped to another width than the slot's
     */
    @Test
    void t324_serverHeaderAndFooter() {
        Frame frame = new Frame();
        Layout layout = new Layout();
        layout.headerRowTop = 29;
        layout.top = 38;
        frame.layout = layout.build();
        MeasuredText<String> wideLine = wide('w', 300);
        MeasuredText<String> shortLine = wide('s', 20);
        MeasuredText<String> footer = wide('f', 30);
        frame.serverHeader = List.of(wideLine, shortLine);
        frame.serverFooter = List.of(footer);

        List<Object> calls = frame.paint();

        int left = backgroundLeft(300);
        int right = backgroundRight(300);
        int headerTop = TabListLayout.TOP_MARGIN + TabListLayout.BACKGROUND_BORDER;
        int footerTop = frame.layout.footerTop();
        assertAll(() -> assertEquals(headerTop, frame.layout.headerTop(), "headerTop"),
                () -> assertEquals(List.of(new Fill(left, headerTop - 1, right, headerTop + 2 * 9, LIST_BACKGROUND), new Text(wideLine.text(), 427 / 2 - 300 / 2, headerTop, WHITE),
                        new Text(shortLine.text(), 427 / 2 - 20 / 2, headerTop + 9, WHITE)), calls.subList(0, 3), "header first"),
                () -> assertEquals(new Fill(left, 29 - 1, right, 38 + 9, LIST_BACKGROUND), calls.get(3), "list background as wide as the header"),
                () -> assertEquals(List.of(new Fill(left, footerTop - 1, right, footerTop + 9, LIST_BACKGROUND), new Text(footer.text(), 427 / 2 - 30 / 2, footerTop, WHITE)),
                        calls.subList(calls.size() - 2, calls.size()), "footer last"),
                () -> assertEquals(320 - 48 - 2 * 1, TabListLayout.availableWidth(320), "availableWidth"));
    }

    /**
     * Bug: a header row drawn when the layout has none, or the line below it still drawn
     */
    @Test
    void t325_headerRowOnlyWhenLayoutHasOne() {
        Frame frame = new Frame();
        TabListLayout layout = frame.layout;
        List<Object> calls = frame.paint();
        assertAll(() -> assertTrue(layout.hasHeaderRow(), "hasHeaderRow"),
                () -> assertEquals(List.of(new Text("Play Time", layout.statLeft(0), 11, GREY), new Text("Deaths", layout.statLeft(1), 11, GREY)), calls.subList(1, 3), "header row"),
                () -> assertEquals(new Fill(100, 20, 100 + layout.slotWidth(), 28, ROW_BACKGROUND), calls.get(3), "the row right after the headers"),
                () -> assertEquals(List.of(), callsOf(calls, Line.class), "no line below the header row"));

        Layout withoutColumns = new Layout();
        withoutColumns.statWidths = List.of();
        withoutColumns.headerRowTop = -1;
        Frame noHeaderRow = new Frame();
        noHeaderRow.layout = withoutColumns.build();
        List<Object> noHeaderCalls = noHeaderRow.paint();
        int slot = noHeaderRow.layout.slotWidth();
        assertAll(() -> assertFalse(noHeaderRow.layout.hasHeaderRow(), "hasHeaderRow"), () -> assertTrue(callsOf(noHeaderCalls, Text.class).stream().noneMatch(t -> t.color() == GREY), "no header"),
                () -> assertEquals(new Fill(backgroundLeft(slot), 20 - 1, backgroundRight(slot), 20 + 9, LIST_BACKGROUND), noHeaderCalls.getFirst(), "background from top - 1"));
    }

    /**
     * Bug: scroll applied the wrong way, to text that fits, or headers not scrolled
     */
    @Test
    void t326_overflowingTextScrolls() {
        // At HOLD_MILLIS + 3000 the name has moved 75 px, while the header stopped at its own overflow of 50
        for (long nowMillis : new long[] { 0, TextScroll.HOLD_MILLIS + 1000, TextScroll.HOLD_MILLIS + 3000 }) {
            int offset = (int) Math.max(0, (nowMillis - TextScroll.HOLD_MILLIS) * TextScroll.PIXELS_PER_SECOND / 1000);
            int headerOffset = Math.min(offset, 50);
            Frame frame = new Frame();
            frame.maxOverflow = 100;
            frame.nowMillis = nowMillis;
            frame.rows = List.of(row(false, wide('n', 140), ObjectiveCell.empty()));
            frame.headers = List.of(wide('h', 80), text("Deaths"));
            TabListLayout layout = frame.layout;
            List<Text> texts = callsOf(frame.paint(), Text.class);

            Frame fitting = new Frame();
            fitting.maxOverflow = 100;
            fitting.nowMillis = nowMillis;
            List<Text> fittingTexts = callsOf(fitting.paint(), Text.class);

            assertAll(() -> assertTrue(texts.contains(new Text("n".repeat(140), layout.nameLeft() - offset, 20, WHITE)), "name at " + nowMillis),
                    () -> assertTrue(texts.contains(new Text("h".repeat(80), layout.statLeft(0) - headerOffset, 11, GREY)), "header at " + nowMillis),
                    () -> assertTrue(fittingTexts.contains(new Text("alex", layout.nameLeft(), 20, WHITE)), "fitting name at " + nowMillis));
        }
    }

    /**
     * Bug: numbers left-aligned, a number that fits exactly moved, an overflowing number cut at its start or not scrolled, vanilla's 5 px rule missing, or something drawn for an empty cell
     */
    @Test
    void t327_scoreObjective() {
        TabListLayout layout = new Layout().build();
        int left = layout.objectiveLeft();

        Frame small = new Frame();
        MeasuredText<String> five = wide('5', 5);
        small.rows = List.of(scoreRow(five, 5));
        assertTrue(small.paint().contains(new Text(five.text(), left + 21 - 5, 20, WHITE)), "5 px right-aligned");

        Frame exact = new Frame();
        MeasuredText<String> sixteen = wide('6', 16);
        exact.rows = List.of(scoreRow(sixteen, 5));
        assertTrue(exact.paint().contains(new Text(sixteen.text(), left + 21 - 16, 20, WHITE)), "16 px with lead 5 fills the column");
        exact.nowMillis = TextScroll.HOLD_MILLIS + 1000;
        assertTrue(exact.paint().contains(new Text(sixteen.text(), left + 21 - 16, 20, WHITE)), "a score that fits does not scroll");

        Frame wideScore = new Frame();
        MeasuredText<String> threeHundred = wide('3', 300);
        wideScore.rows = List.of(scoreRow(threeHundred, 5));
        assertTrue(wideScore.paint().contains(new Text(threeHundred.text(), left + 5, 20, WHITE)), "300 px starts after its lead");
        wideScore.nowMillis = TextScroll.HOLD_MILLIS + 1000;
        assertTrue(wideScore.paint().contains(new Text(threeHundred.text(), left + 5 - TextScroll.PIXELS_PER_SECOND, 20, WHITE)), "300 px moving left");

        Frame tooNarrow = new Frame();
        Layout narrowLayout = new Layout();
        narrowLayout.objectiveWidth = 6;
        tooNarrow.layout = narrowLayout.build();
        tooNarrow.rows = List.of(scoreRow(five, 5));
        assertEquals(List.of(), objectiveColumnCalls(tooNarrow.paint(), tooNarrow.layout), "room 5");

        assertEquals(List.of(), objectiveColumnCalls(new Frame().paint(), layout), "empty cell");
    }

    /**
     * Bug: values left-aligned, or a left-out column drawn
     */
    @Test
    void t328_valuesRightAligned() {
        Frame frame = new Frame();
        TabListLayout layout = frame.layout;
        assertEquals(List.of(new Text("abcde", layout.statLeft(0) + 30 - 5, 20, WHITE), new Text("abc", layout.statLeft(1) + 20 - 3, 20, WHITE)), statTexts(frame.paint()), "two columns");

        Frame oneColumn = new Frame();
        Layout oneColumnLayout = new Layout();
        oneColumnLayout.statWidths = List.of(30);
        oneColumn.layout = oneColumnLayout.build();
        assertEquals(List.of(new Text("abcde", oneColumn.layout.statLeft(0) + 30 - 5, 20, WHITE)), statTexts(oneColumn.paint()), "deaths left out");
    }

    /** The stat values drawn: texts made of the row's values "abcde" and "abc". */
    private static List<Text> statTexts(List<Object> calls) {
        return callsOf(calls, Text.class).stream().filter(t -> t.text().startsWith("abc")).toList();
    }

    /**
     * Bug: hearts drawn in another order than vanilla's (full hearts under empty containers), at their own positions, a dead player's containers drawn, the health text made from another key, or the
     * text fallback missing
     */
    @Test
    void t329_heartObjective() {
        Layout heartsLayout = new Layout();
        heartsLayout.objectiveWidth = 91;
        TabListLayout layout = heartsLayout.build();
        int left = layout.objectiveLeft() + 1;

        // Not blinking: empty containers of hearts 4 to 9, then container and health sprite of 0 to 3
        HeartsLayout steady = HeartsLayout.of(7, 7, false, 90);
        List<Sprite> steadyExpected = new ArrayList<>();
        for (int heart = 4; heart < 10; heart++) {
            steadyExpected.add(new Sprite(ListSprite.HEART_CONTAINER, left + steady.heartX(heart), 20, 9, 9));
        }
        for (int heart = 0; heart < 4; heart++) {
            steadyExpected.add(new Sprite(ListSprite.HEART_CONTAINER, left + steady.heartX(heart), 20, 9, 9));
            steadyExpected.add(new Sprite(heart < 3 ? ListSprite.HEART_FULL : ListSprite.HEART_HALF, left + steady.heartX(heart), 20, 9, 9));
        }
        assertEquals(steadyExpected, heartSprites(paintHearts(layout, heartsRow(7, 7, false))), "not blinking");

        // Blinking with displayed 9: blinking containers of 5 to 9, then for 0 to 4 container, lost sprite and, for 0 to 3, health sprite
        HeartsLayout blinking = HeartsLayout.of(7, 9, true, 90);
        List<Sprite> blinkingExpected = new ArrayList<>();
        for (int heart = 5; heart < 10; heart++) {
            blinkingExpected.add(new Sprite(ListSprite.HEART_CONTAINER_BLINKING, left + blinking.heartX(heart), 20, 9, 9));
        }
        for (int heart = 0; heart < 5; heart++) {
            int x = left + blinking.heartX(heart);
            blinkingExpected.add(new Sprite(ListSprite.HEART_CONTAINER_BLINKING, x, 20, 9, 9));
            blinkingExpected.add(new Sprite(heart < 4 ? ListSprite.HEART_FULL_BLINKING : ListSprite.HEART_HALF_BLINKING, x, 20, 9, 9));
            if (heart < 4) {
                blinkingExpected.add(new Sprite(heart < 3 ? ListSprite.HEART_FULL : ListSprite.HEART_HALF, x, 20, 9, 9));
            }
        }
        assertEquals(blinkingExpected, heartSprites(paintHearts(layout, heartsRow(7, 9, true))), "blinking");

        // A dead player after the blink: nothing, as in vanilla
        assertEquals(List.of(), heartSprites(paintHearts(layout, heartsRow(0, 0, false))), "health 0");

        // As text: "health 3.5" centred in the room, or the bare number when even that does not fit
        int color = HeartsLayout.of(7, 7, false, 40).textColor();
        assertAll(() -> assertTrue(paintHearts(41).contains(new Text("health 3.5", left + (40 - 10) / 2, 20, color)), "width 41"),
                () -> assertTrue(paintHearts(11).contains(new Text("health 3.5", left, 20, color)), "width 11, exactly as wide as the room"),
                () -> assertTrue(paintHearts(8).contains(new Text("3.5", left + (7 - 3) / 2, 20, color)), "width 8"),
                () -> assertTrue(callsOf(paintHearts(8), Text.class).stream().noneMatch(t -> t.text().startsWith("health")), "width 8 without the long text"));
    }

    /** The calls for the default player with health 7, not blinking, in an objective column {@code objectiveWidth} px wide. */
    private static List<Object> paintHearts(int objectiveWidth) {
        Layout layout = new Layout();
        layout.objectiveWidth = objectiveWidth;
        return paintHearts(layout.build(), heartsRow(7, 7, false));
    }

    private static List<Object> paintHearts(TabListLayout layout, FrameRow<String> row) {
        Frame frame = new Frame();
        frame.layout = layout;
        frame.rows = List.of(row);
        return frame.paint();
    }

    /**
     * Bug: spectators not faded, the player's text-background setting ignored, or vanilla's row colour changed
     */
    @Test
    void t331_spectatorAndRowColours() {
        Frame spectator = new Frame();
        spectator.rows = List.of(row(true, text("alex"), ObjectiveCell.empty()));
        spectator.colors = new TabListColors(0x40112233);
        List<Object> calls = spectator.paint();
        TabListLayout layout = spectator.layout;

        assertAll(() -> assertTrue(calls.contains(new Text("alex", layout.nameLeft(), 20, SPECTATOR)), "spectator faded"),
                () -> assertTrue(calls.contains(new Fill(100, 20, 100 + layout.slotWidth(), 28, 0x40112233)), "the player's row colour"),
                () -> assertTrue(new Frame().paint().contains(new Text("alex", layout.nameLeft(), 20, WHITE)), "player white"),
                () -> assertEquals(ROW_BACKGROUND, TabListColors.DEFAULT_ROW_BACKGROUND, "DEFAULT_ROW_BACKGROUND"));
    }

    /**
     * Bug: an empty list background drawn between header and footer
     */
    @Test
    void t332_emptyListDrawsOnlyServerTexts() {
        Frame frame = new Frame();
        Layout empty = new Layout();
        // As compute gives it for no players, a one-line header and stat columns
        empty.rowCount = 0;
        empty.playerCount = 0;
        empty.headerRowTop = 20;
        empty.top = 29;
        frame.layout = empty.build();
        frame.rows = List.of();
        frame.serverHeader = List.of(wide('h', 20));
        frame.serverFooter = List.of(wide('f', 20));
        int slot = frame.layout.slotWidth();
        int left = backgroundLeft(slot);
        int right = backgroundRight(slot);
        int footerTop = frame.layout.footerTop();

        assertEquals(List.of(new Fill(left, 9, right, 10 + 9, LIST_BACKGROUND), new Text("h".repeat(20), 427 / 2 - 10, 10, WHITE), new Fill(left, footerTop - 1, right, footerTop + 9, LIST_BACKGROUND),
                new Text("f".repeat(20), 427 / 2 - 10, footerTop, WHITE)), frame.paint());
    }

    /** A frame with an objective heading {@code width} px wide, whose layout shows it when {@code hasObjectiveHeader}, with the given stat columns. */
    private static Frame objectiveHeading(int width, boolean hasObjectiveHeader, List<Integer> statWidths) {
        Layout layout = new Layout();
        layout.hasObjectiveHeader = hasObjectiveHeader;
        layout.statWidths = statWidths;
        Frame frame = new Frame();
        frame.layout = layout.build();
        frame.objectiveHeader = wide('o', width);
        return frame;
    }

    /**
     * Bug: the heading over the gap, drawn only with stat columns, or drawn when the layout left it out
     */
    @Test
    void t344_objectiveHeading() {
        Frame frame = objectiveHeading(10, true, List.of(30, 20));
        TabListLayout layout = frame.layout;
        int left = layout.objectiveLeft();
        Text heading = new Text("o".repeat(10), left + 1, 11, GREY);
        List<Object> calls = frame.paint();
        assertAll(() -> assertEquals(heading, calls.get(1), "heading first in the header row"),
                () -> assertEquals(new Text("Play Time", layout.statLeft(0), 11, GREY), calls.get(2), "stat headers after it"));

        Frame alone = objectiveHeading(10, true, List.of());
        List<Object> aloneCalls = alone.paint();
        int aloneLeft = alone.layout.objectiveLeft();
        assertAll(() -> assertEquals(new Text("o".repeat(10), aloneLeft + 1, 11, GREY), aloneCalls.get(1), "without stat columns: the heading"),
                () -> assertEquals(1, callsOf(aloneCalls, Text.class).stream().filter(t -> t.color() == GREY).count(), "without stat columns: the heading alone"));

        List<Text> leftOut = callsOf(objectiveHeading(10, false, List.of(30, 20)).paint(), Text.class);
        assertTrue(leftOut.stream().noneMatch(t -> t.text().startsWith("o")), "left out by the layout");
    }

    /**
     * Bug: the heading not scrolled, or its overflow worked out without the gap
     */
    @Test
    void t345_objectiveHeadingScrolls() {
        Frame moving = objectiveHeading(50, true, List.of(30, 20));
        moving.maxOverflow = 1 + 50 - 21;
        moving.nowMillis = TextScroll.HOLD_MILLIS + 1000;
        Frame atEnd = objectiveHeading(50, true, List.of(30, 20));
        atEnd.maxOverflow = 1 + 50 - 21;
        atEnd.nowMillis = TextScroll.HOLD_MILLIS + 2000;
        int left = moving.layout.objectiveLeft();

        assertAll(() -> assertTrue(moving.paint().contains(new Text("o".repeat(50), left + 1 - TextScroll.PIXELS_PER_SECOND, 11, GREY)), "moving left"),
                () -> assertTrue(atEnd.paint().contains(new Text("o".repeat(50), left + 1 - 30, 11, GREY)), "at its end"));
    }

    /**
     * Bug: icon drawn over the text, or on a header without one
     */
    @Test
    void t501_headerIconBeforeItsText() {
        Frame frame = new Frame();
        frame.headerIcons = List.of("minecraft:diamond_ore", "");
        TabListLayout layout = frame.layout;
        int left = layout.statLeft(0);

        List<Object> calls = frame.paint();

        Item icon = new Item("minecraft:diamond_ore", left, 11);
        int iconIndex = calls.indexOf(icon);
        // The icon's 9 px written out, so a wrong HEADER_ICON_WIDTH shows up here
        assertAll(() -> assertEquals(List.of(icon), callsOf(calls, Item.class), "one icon, at the first header's left"),
                () -> assertTrue(calls.contains(new Text("Play Time", left + 9, 11, GREY)), "the text after the icon"),
                () -> assertTrue(calls.contains(new Text("Deaths", layout.statLeft(1), 11, GREY)), "a header without icon at its column's left"),
                () -> assertTrue(iconIndex < calls.indexOf(new Text("Play Time", left + 9, 11, GREY)), "the icon drawn before the text"));

        Frame withoutIcons = new Frame();
        assertEquals(List.of(), callsOf(withoutIcons.paint(), Item.class), "no icon without one");
    }

    /**
     * Bug: a scrolling header scrolling its text but not its icon, or the icon's width left out of the overflow
     */
    @Test
    void t501_headerIconScrollsWithItsText() {
        // 80 px of text and the 9 px icon in a 30 px column overflow by 59; at HOLD_MILLIS + 3000 the scroll has passed that
        for (long nowMillis : new long[] { 0, TextScroll.HOLD_MILLIS + 1000, TextScroll.HOLD_MILLIS + 3000 }) {
            int offset = (int) Math.max(0, (nowMillis - TextScroll.HOLD_MILLIS) * TextScroll.PIXELS_PER_SECOND / 1000);
            int headerOffset = Math.min(offset, 80 + 9 - 30);
            Frame frame = new Frame();
            frame.maxOverflow = 100;
            frame.nowMillis = nowMillis;
            frame.headers = List.of(wide('h', 80), text("Deaths"));
            frame.headerIcons = List.of("minecraft:diamond_ore", "");
            int left = frame.layout.statLeft(0);

            List<Object> calls = frame.paint();

            assertAll(() -> assertTrue(calls.contains(new Item("minecraft:diamond_ore", left - headerOffset, 11)), "icon at " + nowMillis),
                    () -> assertTrue(calls.contains(new Text("h".repeat(80), left + 9 - headerOffset, 11, GREY)), "text at " + nowMillis));
        }
    }

    /**
     * Bug: the bar drawn without being needed, at another place or size than the layout's, the handle under its track, or the last row kept for "+N more"
     */
    @Test
    void t512_scrollBarBesideTheList() {
        Layout scrolling = new Layout();
        scrolling.rowCount = 20;
        scrolling.playerCount = 50;
        scrolling.firstPlayer = 15;
        Frame frame = new Frame();
        frame.layout = scrolling.build();
        frame.rows = manyRows(50);
        TabListLayout layout = frame.layout;
        int barLeft = backgroundRight(layout.slotWidth()) + 1;
        List<Head> heads = new ArrayList<>();
        for (int r = 0; r < 20; r++) {
            heads.add(new Head(A, 100, layout.rowTop(r)));
        }

        List<Object> calls = frame.paint();

        // Sizes written out: the bar is 6 px wide, the track 20 × 9 = 180 px high, the handle 180 × 20 / 50 = 72 px, halfway down its 108 px of room
        assertAll(
                () -> assertEquals(List.of(new Sprite(ListSprite.SCROLLER_BACKGROUND, barLeft, 20, 6, 180), new Sprite(ListSprite.SCROLLER, barLeft, 20 + 54, 6, 72)), scrollSprites(calls),
                        "the track, then the handle on top"),
                () -> assertEquals(heads, callsOf(calls, Head.class), "a player in every row"),
                () -> assertTrue(callsOf(calls, Text.class).stream().noneMatch(t -> t.text().contains("more") || t.text().startsWith("+")), "no +N more"),
                () -> assertEquals(List.of(), scrollSprites(new Frame().paint()), "no bar when everyone fits"));
    }

    /**
     * The scroll bar's sprites, in drawing order.
     *
     * @param calls every drawing call of a frame
     * @return the track's and the handle's sprites among them
     */
    private static List<Sprite> scrollSprites(List<Object> calls) {
        return callsOf(calls, Sprite.class).stream().filter(s -> s.sprite() == ListSprite.SCROLLER || s.sprite() == ListSprite.SCROLLER_BACKGROUND).toList();
    }

    /** The parts of the list drawn inside a clip, each as the calls from its scissor to the end of it. */
    private static List<List<Object>> clippedParts(List<Object> calls) {
        List<List<Object>> parts = new ArrayList<>();
        for (int i = 0; i < calls.size(); i++) {
            if (calls.get(i) instanceof Scissor) {
                parts.add(calls.subList(i, i + calls.subList(i, calls.size()).indexOf(new NoScissor()) + 1));
            }
        }
        return parts;
    }

    /**
     * Bug: a draw call per text, as each clip starts one, or a text drawn over its neighbour
     */
    @Test
    void t594_onlyWhatIsTooWideIsClipped() {
        for (int tooWide = 0; tooWide <= 1; tooWide++) {
            // The default layout's rooms: name 40, objective 21 of which its heading gets 20, the first stat column 30 of which the icon takes 9
            MeasuredText<String> name = wide('n', 40 + tooWide);
            MeasuredText<String> score = wide('5', 16 + tooWide);
            MeasuredText<String> heading = wide('o', 20 + tooWide);
            MeasuredText<String> header = wide('h', 21 + tooWide);
            Frame frame = objectiveHeading(0, true, List.of(30, 20));
            frame.objectiveHeader = heading;
            frame.headers = List.of(header, text("Deaths"));
            frame.headerIcons = List.of("minecraft:diamond_ore", "");
            frame.rows = List.of(new FrameRow<>(A, name, false, new ObjectiveCell.Score<>(score, 5), List.of(text("abcde"), text("abc")), ListSprite.PING_5));
            TabListLayout layout = frame.layout;
            int objective = layout.objectiveLeft();
            int stat = layout.statLeft(0);

            List<List<Object>> expected = tooWide == 0 ? List.of()
                    : List.of(List.of(new Scissor(objective + 1, 11, objective + 21, 20), new Text(heading.text(), objective + 1, 11, GREY), new NoScissor()),
                            List.of(new Scissor(stat, 11, stat + 30, 20), new Item("minecraft:diamond_ore", stat, 11), new Text(header.text(), stat + 9, 11, GREY), new NoScissor()),
                            List.of(new Scissor(layout.nameLeft(), 20, layout.nameLeft() + 40, 29), new Text(name.text(), layout.nameLeft(), 20, WHITE), new NoScissor()),
                            List.of(new Scissor(objective, 20, objective + 21, 29), new Text(score.text(), objective + 5, 20, WHITE), new NoScissor()));
            List<Object> calls = frame.paint();
            assertEquals(expected, clippedParts(calls), tooWide + " px too wide");
            assertEquals(expected.size(), callsOf(calls, NoScissor.class).size(), "clips ended, " + tooWide + " px too wide");
        }
    }

    /**
     * Bug: a row's background drawn over another row's text, or a layer, and with it more draw calls, per row
     */
    @Test
    void t595_rowsInLayers() {
        Frame frame = new Frame();
        Layout layout = new Layout();
        layout.rowCount = 12;
        layout.playerCount = 12;
        frame.layout = layout.build();
        List<FrameRow<String>> rows = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            rows.add(row(false, text("p" + i), ObjectiveCell.empty()));
        }
        frame.rows = rows;

        List<Object> calls = frame.paint();

        int firstLayer = calls.indexOf(new Layer());
        List<Fill> fills = callsOf(calls, Fill.class);
        List<Integer> layerBeforeRow = new ArrayList<>();
        int row = 0;
        for (int i = 0; i < calls.size(); i++) {
            if (calls.get(i) instanceof Head) {
                if (calls.get(i - 1) instanceof Layer) {
                    layerBeforeRow.add(row);
                }
                row++;
            }
        }
        assertAll(() -> assertEquals(13, fills.size(), "the list's background and one per row"), () -> assertEquals(fills, callsOf(calls.subList(0, firstLayer), Fill.class), "all before the rows"),
                () -> assertEquals(List.of(0, 5, 10), layerBeforeRow, "rows that start a layer"), () -> assertEquals(3, callsOf(calls, Layer.class).size(), "layers"));
    }
}
