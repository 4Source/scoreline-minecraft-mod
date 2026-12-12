package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Where the settings screen's parts go across windows of several sizes.
 */
public class SettingsScreenLayoutTest {
    /**
     * Bug: the content not centred, uneven insets at the column's edges and on either side of the line, the docs button not ending where the rule ends, Reset past the row, or a scroll bar beside the
     * line instead of on it
     */
    @Test
    void t545_wideWindowHasThePanelBesideTheList() {
        SettingsScreenLayout layout = SettingsScreenLayout.withPanel(640, 30, 200);

        assertEquals(new SettingsScreenLayout(100, 440, true, 30, 200), layout);
        assertEquals(540, layout.right());
        assertEquals(416, layout.searchWidth());
        assertEquals(520, layout.clearX());
        assertEquals(layout.right(), layout.clearX() + SettingsScreenLayout.ICON_BUTTON_SIZE, "the clear button ends at the column's edge");
        assertEquals(105, layout.rowLeft());
        assertEquals(414, layout.separatorX());
        assertEquals(409, layout.rowRight());
        assertEquals(304, layout.rowWidth());
        assertEquals(156, layout.nameWidth());
        assertEquals(265, layout.controlX());
        assertEquals(389, layout.resetX());
        assertEquals(layout.rowRight(), layout.resetX() + SettingsScreenLayout.ICON_BUTTON_SIZE, "Reset ends at the row's edge");
        assertEquals(412, layout.scrollBarX());
        assertEquals(318, layout.listWidth());
        assertEquals(420, layout.panelLeft());
        assertEquals(535, layout.panelRight());
        assertEquals(115, layout.panelWidth());
        assertEquals(519, layout.docsX());
        assertEquals(95, layout.headingWidth());

        int inset = SettingsScreenLayout.INSET;
        assertEquals(inset, layout.rowLeft() - layout.left(), "the name's inset from the column's edge");
        assertEquals(inset, layout.separatorX() - layout.rowRight(), "Reset's inset from the line");
        assertEquals(inset, layout.panelLeft() - layout.separatorX() - 1, "the panel's inset from the line");
        assertEquals(inset, layout.right() - layout.panelRight(), "the panel's inset from the column's edge");
        assertEquals(layout.panelRight(), layout.docsX() + SettingsScreenLayout.DOCS_BUTTON_SIZE, "the docs button ends where the rule ends");
    }

    /**
     * Bug: the panel kept when the list has no room for a row, or dropped one pixel too early; without the panel, the scroll bar outside the column; a negative width on a tiny window
     */
    @Test
    void t546_narrowWindowDropsThePanel() {
        SettingsScreenLayout justWide = SettingsScreenLayout.withPanel(380, 30, 200);
        assertEquals(364, justWide.width());
        assertTrue(justWide.hasPanel());
        assertEquals(80, justWide.nameWidth());

        SettingsScreenLayout tooNarrow = SettingsScreenLayout.withPanel(379, 30, 200);
        assertEquals(363, tooNarrow.width());
        assertFalse(tooNarrow.hasPanel());
        assertEquals(tooNarrow.right() - 6, tooNarrow.separatorX());
        assertEquals(347, tooNarrow.rowWidth());
        assertEquals(199, tooNarrow.nameWidth());
        assertEquals(tooNarrow.right() - 2, tooNarrow.scrollBarX() + SettingsScreenLayout.SCROLLBAR_WIDTH, "the scroll bar inside the column");

        assertEquals(0, SettingsScreenLayout.withPanel(100, 30, 200).nameWidth());
    }

    /**
     * Bug: uneven space above and below the search field, the list overlapping the header separator, the panel's heading not below the list's top, or a negative list height in a low window
     */
    @Test
    void t553_searchListAndPanelStackDownTheWindow() {
        SettingsScreenLayout layout = SettingsScreenLayout.withPanel(640, 30, 200);

        assertEquals(34, layout.searchY());
        assertEquals(60, layout.listTop());
        int separatorTop = layout.listTop() - SettingsScreenLayout.SEPARATOR_HEIGHT;
        assertEquals(layout.searchY() - layout.top(), separatorTop - (layout.searchY() + SettingsScreenLayout.WIDGET_HEIGHT), "the same space above and below the search field");
        assertEquals(140, layout.listHeight());
        assertEquals(64, layout.panelTop());

        assertEquals(1, SettingsScreenLayout.withPanel(640, 30, 61).listHeight());
        assertEquals(0, SettingsScreenLayout.withPanel(640, 30, 60).listHeight());
        assertEquals(0, SettingsScreenLayout.withPanel(640, 30, 50).listHeight());
    }

    /**
     * Bug: the stat picker's frame differing from the settings screen's, or room kept for a panel it does not have
     */
    @Test
    void t581_withoutPanelKeepsTheColumn() {
        SettingsScreenLayout settings = SettingsScreenLayout.withPanel(640, 30, 200);
        SettingsScreenLayout picker = SettingsScreenLayout.withoutPanel(640, 30, 200);

        assertEquals(new SettingsScreenLayout(100, 440, false, 30, 200), picker);
        assertEquals(settings.searchWidth(), picker.searchWidth());
        assertEquals(settings.listTop(), picker.listTop());
        assertEquals(424, picker.rowWidth());
    }
}
