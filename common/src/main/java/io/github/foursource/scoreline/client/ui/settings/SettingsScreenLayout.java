package io.github.foursource.scoreline.client.ui.settings;

/**
 * Where the parts of the settings screen go, and those of the stat picker, which has no description panel: a column, centred, holds the search field and its clear button across its whole width, and
 * below them the list with the description panel beside it; the separators and the list's background span the column. Rows and panel keep the same inset from the column's edges and from the vertical
 * line between them; while the list scrolls, its scroll bar takes the line's place. The panel is left out when the list would have no room left for a row. The screen only draws at the places this
 * gives.
 *
 * @param left the column's left edge
 * @param width the column's width, which the search field and its clear button span
 * @param hasPanel whether the description panel is shown beside the list; without it a row's description shows as a tooltip
 * @param top the y below the tab bar's line, where the content starts
 * @param bottom the y above the footer, where the list ends
 */
public record SettingsScreenLayout(int left, int width, boolean hasPanel, int top, int bottom) {
    /** The space at each side of the window. */
    public static final int MARGIN = 8;
    /** The widest the column gets, so the name and its control stay close together on a wide window. */
    public static final int MAX_WIDTH = 440;
    /** The width of the description panel, up to the column's right edge. */
    public static final int PANEL_WIDTH = 120;
    /** The space between the column's edges or the vertical line and the rows' or the panel's content. */
    public static final int INSET = 5;
    /** The width of vanilla's scroll bar. */
    public static final int SCROLLBAR_WIDTH = 6;
    /** The narrowest room for a row's name, below which the list takes the panel's room; a longer name scrolls. */
    public static final int MIN_NAME_WIDTH = 80;
    /** The width of a control, which shows only the value. */
    public static final int CONTROL_WIDTH = 120;
    /** The width and height of an icon button: Reset and the search's clear button. */
    public static final int ICON_BUTTON_SIZE = 20;
    /** The width and height of the docs button beside the panel's heading. */
    public static final int DOCS_BUTTON_SIZE = 16;
    /** The height of the search field, a control and an icon button, as vanilla's. */
    public static final int WIDGET_HEIGHT = 20;
    /** The height of vanilla's header and footer separators. */
    public static final int SEPARATOR_HEIGHT = 2;
    /** The space between a row's name, its control and its Reset button, and between the search field and its clear button. */
    public static final int GAP = 4;
    /** The height of a row: a widget and a gap below it. */
    public static final int ROW_HEIGHT = WIDGET_HEIGHT + GAP;
    /** The space above and below the search field, and above the panel's heading. */
    public static final int SPACING = 4;
    /** The parts of a row besides its name: the gaps before the control and Reset, the control and Reset. */
    private static final int ROW_WITHOUT_NAME = GAP + CONTROL_WIDTH + GAP + ICON_BUTTON_SIZE;
    /** The room the panel takes from a row: the panel, the inset on each side of the line, and the line. */
    private static final int PANEL_SPACE = PANEL_WIDTH + INSET + 1 + INSET;

    /**
     * Places the screen's parts for a window.
     *
     * @param screenWidth the window's width in GUI pixels
     * @param top the y below the tab bar's line
     * @param bottom the y above the footer
     * @return the layout: the panel beside the list if the list keeps room for a row's narrowest name, else the list alone
     */
    public static SettingsScreenLayout withPanel(int screenWidth, int top, int bottom) {
        SettingsScreenLayout alone = withoutPanel(screenWidth, top, bottom);
        int rowWithPanel = alone.width - INSET - PANEL_SPACE;
        return new SettingsScreenLayout(alone.left, alone.width, rowWithPanel >= MIN_NAME_WIDTH + ROW_WITHOUT_NAME, top, bottom);
    }

    /**
     * Places the parts of a screen that never has a description panel, such as the stat picker: the same column, with the list across its whole width.
     *
     * @param screenWidth the window's width in GUI pixels
     * @param top the y below the tab bar's line
     * @param bottom the y above the footer
     * @return the layout without the panel
     */
    public static SettingsScreenLayout withoutPanel(int screenWidth, int top, int bottom) {
        int width = Math.min(screenWidth - 2 * MARGIN, MAX_WIDTH);
        int left = (screenWidth - width) / 2;
        return new SettingsScreenLayout(left, width, false, top, bottom);
    }

    /**
     * The column's right edge, where the clear button, the panel and the docs button end.
     *
     * @return the first x right of the column
     */
    public int right() {
        return left + width;
    }

    /**
     * The search field's top.
     *
     * @return the y one spacing below the tab bar's line
     */
    public int searchY() {
        return top + SPACING;
    }

    /**
     * The search field's width, which leaves room for the clear button at the column's right edge.
     *
     * @return the column's width less the clear button and the gap before it
     */
    public int searchWidth() {
        return width - GAP - ICON_BUTTON_SIZE;
    }

    /**
     * The clear button's left edge.
     *
     * @return the x one gap right of the search field
     */
    public int clearX() {
        return left + searchWidth() + GAP;
    }

    /**
     * The list's top, below the header separator, which lies one spacing below the search field so the space below the field matches the one above it.
     *
     * @return the first y of the list
     */
    public int listTop() {
        return searchY() + WIDGET_HEIGHT + SPACING + SEPARATOR_HEIGHT;
    }

    /**
     * The list's height, down to the footer separator.
     *
     * @return the list's height, never below 0
     */
    public int listHeight() {
        return Math.max(0, bottom - listTop());
    }

    /**
     * The left edge of the rows, one inset inside the column.
     *
     * @return the x where a row's name starts
     */
    public int rowLeft() {
        return left + INSET;
    }

    /**
     * The right edge of the rows, one inset left of the vertical line, or, without the panel, of where it would be.
     *
     * @return the first x right of a row's Reset button
     */
    public int rowRight() {
        return separatorX() - INSET;
    }

    /**
     * The room for a row's name, left of its control.
     *
     * @return the row's width less the control, Reset and the gaps; never below 0, even in a window too small for a row
     */
    public int nameWidth() {
        return Math.max(0, rowWidth() - ROW_WITHOUT_NAME);
    }

    /**
     * The width of a row, from its name to its Reset button.
     *
     * @return the room between the rows' left and right edges
     */
    public int rowWidth() {
        return rowRight() - rowLeft();
    }

    /**
     * The list's width, from the column's left edge to its scroll bar's right edge, so the bar takes clicks.
     *
     * @return the list's width in pixels
     */
    public int listWidth() {
        return scrollBarX() + SCROLLBAR_WIDTH - left;
    }

    /**
     * A row's control's left edge.
     *
     * @return the x one gap right of the name's room
     */
    public int controlX() {
        return rowLeft() + nameWidth() + GAP;
    }

    /**
     * A row's Reset button's left edge.
     *
     * @return the x one gap right of the control
     */
    public int resetX() {
        return controlX() + CONTROL_WIDTH + GAP;
    }

    /**
     * The list's scroll bar's left edge, which centres the bar on the vertical line it takes the place of.
     *
     * @return the x two pixels left of the line
     */
    public int scrollBarX() {
        return separatorX() - (SCROLLBAR_WIDTH - 1) / 2;
    }

    /**
     * The x of the vertical line between the list and the panel; without the panel, where the line would be, one inset inside the column's right edge, which places the scroll bar.
     *
     * @return the line's x
     */
    public int separatorX() {
        return (hasPanel ? panelLeft() : right()) - INSET - 1;
    }

    /**
     * The panel's left edge, one inset right of the vertical line.
     *
     * @return the first x of the panel's content
     */
    public int panelLeft() {
        return right() - PANEL_WIDTH;
    }

    /**
     * The panel's right edge, one inset inside the column's, where the rule, the docs button, the description and the facts end.
     *
     * @return the first x right of the panel's content
     */
    public int panelRight() {
        return right() - INSET;
    }

    /**
     * The width of the panel's content, which the description wraps to and the rule below the heading spans.
     *
     * @return the room between the panel's edges
     */
    public int panelWidth() {
        return panelRight() - panelLeft();
    }

    /**
     * The panel's top, where its heading and the docs button start.
     *
     * @return the y one spacing below the list's top
     */
    public int panelTop() {
        return listTop() + SPACING;
    }

    /**
     * The docs button's left edge, so it ends where the rule below the heading ends.
     *
     * @return the x that puts the docs button's right edge on the panel's
     */
    public int docsX() {
        return panelRight() - DOCS_BUTTON_SIZE;
    }

    /**
     * The width the panel's heading wraps to, left of the docs button.
     *
     * @return the panel's width less the docs button and a gap
     */
    public int headingWidth() {
        return panelWidth() - DOCS_BUTTON_SIZE - GAP;
    }
}
