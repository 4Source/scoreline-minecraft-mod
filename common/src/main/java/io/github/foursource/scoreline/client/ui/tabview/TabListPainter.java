package io.github.foursource.scoreline.client.ui.tabview;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Draws a decided frame of the list onto a {@link TabListCanvas}: what is drawn, in which order, colours and words. Plain Java.
 * <p>
 * Every x and y comes from the layout's position methods; the painter adds only the texts' alignment and scrolling. It decides nothing about the content: that is {@link TabListState}'s.
 */
public final class TabListPainter {
    /** Vanilla's translation key for a health objective's value as text. */
    public static final String HEALTH_KEY = "multiplayer.player.list.hp";
    /** Scoreline's translation key for the row that counts the players without a row. */
    public static final String MORE_PLAYERS_KEY = "scoreline.tablist.more_players";

    /** The widest room for the objective in which vanilla still draws nothing. */
    private static final int MAX_HIDDEN_OBJECTIVE_ROOM = 5;

    private TabListPainter() {}

    /**
     * Draws the server's header, the list and the server's footer, in this order, so later parts lie on top of earlier ones.
     *
     * @param <T> the type of the texts the game draws
     * @param frame what to draw and where
     * @param colors the colours to draw in
     * @param texts makes the texts the painter adds: the health and "+N more"
     * @param canvas what to draw on
     */
    public static <T> void paint(TabListFrame<T> frame, TabListColors colors, TabListTexts<T> texts, TabListCanvas<T> canvas) {
        TabListLayout layout = frame.layout();

        // One background width for header, list and footer: the widest of them, centred as in vanilla
        int contentWidth = layout.slotWidth();
        for (MeasuredText<T> line : frame.serverHeader()) {
            contentWidth = Math.max(contentWidth, line.width());
        }
        for (MeasuredText<T> line : frame.serverFooter()) {
            contentWidth = Math.max(contentWidth, line.width());
        }

        int backgroundLeft = frame.screenWidth() / 2 - contentWidth / 2 - TabListLayout.BACKGROUND_BORDER;
        int backgroundRight = frame.screenWidth() / 2 + contentWidth / 2 + TabListLayout.BACKGROUND_BORDER;

        drawCenteredLines(canvas, backgroundLeft, backgroundRight, frame.screenWidth(), layout.headerTop(), frame.serverHeader(), colors);

        // Without rows only the server's header and footer are drawn; with rows the list is drawn even when no player fits, for "+N more"
        if (layout.rowCount() > 0) {
            int listTop = layout.hasHeaderRow() ? layout.headerRowTop() : layout.top();
            canvas.fill(backgroundLeft, listTop - TabListLayout.BACKGROUND_BORDER, backgroundRight, layout.top() + layout.rowCount() * TabListLayout.ROW_HEIGHT, colors.listBackground());

            drawHeaderRow(canvas, layout, frame.scroll(), frame.headers(), frame.headerIcons(), frame.objectiveHeader(), colors.secondary());
            List<FrameRow<T>> shownRows = frame.shownRows();
            for (int r = 0; r < shownRows.size(); r++) {
                drawRow(canvas, layout, layout.rowTop(r), frame.scroll(), shownRows.get(r), texts, colors);
            }

            if (layout.morePlayers() > 0) {
                // In the row below the last shown player, centred in the slot
                int y = layout.rowTop(layout.shownPlayers());
                drawRowBackground(canvas, layout, y, colors.rowBackground());
                MeasuredText<T> moreText = texts.translatable(MORE_PLAYERS_KEY, layout.morePlayers());
                canvas.text(moreText.text(), layout.left() + (layout.slotWidth() - moreText.width()) / 2, y, colors.secondary());
            }
        }

        drawCenteredLines(canvas, backgroundLeft, backgroundRight, frame.screenWidth(), layout.footerTop(), frame.serverFooter(), colors);
    }

    /**
     * The server's header or footer: its background, then each line centred on the screen, one row height apart. Nothing when there are no lines.
     *
     * @param backgroundLeft the left edge of the background, shared with the list
     * @param backgroundRight the right edge of the background, shared with the list
     * @param screenWidth the width the lines are centred in
     * @param y the top of the first line
     * @param lines the lines, already wrapped
     * @param colors the colours of the background and the text
     */
    private static <T> void drawCenteredLines(TabListCanvas<T> canvas, int backgroundLeft, int backgroundRight, int screenWidth, int y, List<MeasuredText<T>> lines, TabListColors colors) {
        if (!lines.isEmpty()) {
            canvas.fill(backgroundLeft, y - TabListLayout.BACKGROUND_BORDER, backgroundRight, y + lines.size() * TabListLayout.ROW_HEIGHT, colors.listBackground());
            for (MeasuredText<T> line : lines) {
                canvas.text(line.text(), screenWidth / 2 - line.width() / 2, y, colors.text());
                y += TabListLayout.ROW_HEIGHT;
            }
        }
    }

    /**
     * The headings above their columns: the objective's first, after its gap, when the layout shows it, then the stat headers, each with its icon before the text when it has one. Each heading is
     * clipped to its column and scrolls when it is wider, the icon with its text. Nothing without a header row.
     *
     * @param headers one header per stat column
     * @param headerIcons one item ID per header; empty text for a header without an icon
     * @param objectiveHeader the objective's heading; only read when the layout {@link TabListLayout#hasObjectiveHeader() has one}, which it never has without one
     * @param color the colour of the headings
     */
    private static <T> void drawHeaderRow(TabListCanvas<T> canvas, TabListLayout layout, TextScroll scroll, List<MeasuredText<T>> headers, List<String> headerIcons,
            @Nullable MeasuredText<T> objectiveHeader, int color) {
        if (layout.hasObjectiveHeader()) {
            int objectiveLeft = layout.objectiveLeft() + ObjectiveCell.GAP;
            int objectiveWidth = layout.objectiveWidth();
            canvas.enableScissor(objectiveLeft, layout.headerRowTop(), layout.objectiveLeft() + objectiveWidth, layout.top());
            canvas.text(objectiveHeader.text(), objectiveLeft - scroll.offset(ObjectiveCell.GAP + objectiveHeader.width() - objectiveWidth), layout.headerRowTop(), color);
            canvas.disableScissor();
        }
        if (layout.hasHeaderRow()) {
            for (int c = 0; c < layout.statWidths().size(); c++) {
                int statLeft = layout.statLeft(c);
                int statWidth = layout.statWidths().get(c);
                MeasuredText<T> header = headers.get(c);
                String iconId = headerIcons.get(c);
                int iconWidth = iconId.isEmpty() ? 0 : TabListLayout.HEADER_ICON_WIDTH;
                int left = statLeft - scroll.offset(iconWidth + header.width() - statWidth);
                canvas.enableScissor(statLeft, layout.headerRowTop(), statLeft + statWidth, layout.top());
                if (!iconId.isEmpty()) {
                    canvas.drawItem(iconId, left, layout.headerRowTop());
                }
                canvas.text(header.text(), left + iconWidth, layout.headerRowTop(), color);
                canvas.disableScissor();
            }
        }
    }

    /**
     * One player's row, cell by cell: background, head, name, objective, stat values and ping.
     *
     * @param y the row's top
     * @param row the row's cells
     */
    private static <T> void drawRow(TabListCanvas<T> canvas, TabListLayout layout, int y, TextScroll scroll, FrameRow<T> row, TabListTexts<T> texts, TabListColors colors) {
        drawRowBackground(canvas, layout, y, colors.rowBackground());

        // Heads only on a server in online mode, as in vanilla's list
        if (layout.showsHeads()) {
            canvas.drawHead(row.player(), layout.left(), y);
        }

        // The name, clipped to its column; a wider one scrolls
        int nameLeft = layout.nameLeft();
        canvas.enableScissor(nameLeft, y, nameLeft + layout.nameWidth(), y + TabListLayout.ROW_HEIGHT);
        canvas.text(row.name().text(), nameLeft - scroll.offset(row.name().width() - layout.nameWidth()), y, row.isSpectator() ? colors.spectatorText() : colors.text());
        canvas.disableScissor();

        drawObjective(canvas, texts, layout, scroll, row.objective(), y, colors.text());

        // Only the columns the layout kept; each value right-aligned in its column
        for (int c = 0; c < layout.statWidths().size(); c++) {
            MeasuredText<T> stat = row.stats().get(c);
            canvas.text(stat.text(), layout.statLeft(c) + layout.statWidths().get(c) - stat.width(), y, colors.text());
        }

        canvas.drawSprite(row.ping(), layout.pingLeft(), y, TabListLayout.PING_ICON_WIDTH, TabListLayout.PING_ICON_HEIGHT);
    }

    /** A row's background across the slot, one pixel less high than the row, so a line of the list's background shows between rows, as in vanilla. */
    private static <T> void drawRowBackground(TabListCanvas<T> canvas, TabListLayout layout, int y, int color) {
        canvas.fill(layout.left(), y, layout.left() + layout.slotWidth(), y + TabListLayout.ROW_HEIGHT - 1, color);
    }

    /**
     * The objective's cell. Nothing when the room after the gap is at most {@value #MAX_HIDDEN_OBJECTIVE_ROOM} px, as vanilla's list.
     *
     * @param cell what the cell shows
     * @param y the row's top
     * @param textColor the colour of a score
     */
    private static <T> void drawObjective(TabListCanvas<T> canvas, TabListTexts<T> texts, TabListLayout layout, TextScroll scroll, ObjectiveCell<T> cell, int y, int textColor) {
        int room = layout.objectiveWidth() - ObjectiveCell.GAP;
        if (room <= MAX_HIDDEN_OBJECTIVE_ROOM) {
            return;
        }
        switch (cell) {
        case ObjectiveCell.Empty<T> _ -> {
        }
        case ObjectiveCell.Score<T> score -> drawScore(canvas, layout, scroll, score, y, textColor);
        case ObjectiveCell.Hearts<T> hearts -> drawHearts(canvas, texts, hearts, layout.objectiveLeft() + ObjectiveCell.GAP, room, y);
        }
    }

    /**
     * A score, clipped to the column: right-aligned when it fits; wider, it starts after its lead and scrolls. One expression for both, so "fits exactly" has no branch.
     *
     * @param y the row's top
     * @param textColor the score's colour
     */
    private static <T> void drawScore(TabListCanvas<T> canvas, TabListLayout layout, TextScroll scroll, ObjectiveCell.Score<T> score, int y, int textColor) {
        int left = layout.objectiveLeft();
        int column = layout.objectiveWidth();
        int x = left + Math.max(column, score.width()) - score.text().width() - scroll.offset(score.width() - column);
        canvas.enableScissor(left, y, left + column, y + TabListLayout.ROW_HEIGHT);
        canvas.text(score.text().text(), x, y, textColor);
        canvas.disableScissor();
    }

    /**
     * A health objective's hearts, in vanilla's order: the empty containers first, then for each drawn heart its container, the lost health and the health on top. When the hearts are too close
     * together, the health as text instead, centred in the room; as the bare number when the translated text does not fit.
     *
     * @param left where the room starts, after the gap
     * @param room the width for the hearts
     * @param y the row's top
     */
    private static <T> void drawHearts(TabListCanvas<T> canvas, TabListTexts<T> texts, ObjectiveCell.Hearts<T> cell, int left, int room, int y) {
        HeartsLayout hearts = HeartsLayout.of(cell.health(), cell.displayedHealth(), cell.isBlinking(), room);
        if (hearts.isEmpty()) {
            return;
        }
        if (hearts.isText()) {
            MeasuredText<T> text = texts.translatable(HEALTH_KEY, hearts.hearts());
            if (text.width() > room) {
                text = texts.literal(Float.toString(hearts.hearts()));
            }
            canvas.text(text.text(), left + (room - text.width()) / 2, y, hearts.textColor());
            return;
        }
        for (int heart = hearts.fullHearts(); heart < hearts.slots(); heart++) {
            canvas.drawSprite(hearts.container(), left + hearts.heartX(heart), y, HeartsLayout.HEART_SIZE, HeartsLayout.HEART_SIZE);
        }
        for (int heart = 0; heart < hearts.fullHearts(); heart++) {
            int x = left + hearts.heartX(heart);
            canvas.drawSprite(hearts.container(), x, y, HeartsLayout.HEART_SIZE, HeartsLayout.HEART_SIZE);
            ListSprite lost = hearts.lostSprite(heart);
            if (lost != null) {
                canvas.drawSprite(lost, x, y, HeartsLayout.HEART_SIZE, HeartsLayout.HEART_SIZE);
            }
            ListSprite health = hearts.healthSprite(heart);
            if (health != null) {
                canvas.drawSprite(health, x, y, HeartsLayout.HEART_SIZE, HeartsLayout.HEART_SIZE);
            }
        }
    }
}
