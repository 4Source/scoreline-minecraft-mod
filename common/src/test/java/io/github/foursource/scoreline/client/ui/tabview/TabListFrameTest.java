package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

public class TabListFrameTest {
    /**
     * A frame with one player and no stat columns, whose slot is exactly {@code slotWidth} wide.
     *
     * @param screenWidth the width of the GUI drawing area
     * @param slotWidth the slot's width: head 9, the name, ping 13
     * @param serverHeader the server's header lines
     * @param serverFooter the server's footer lines
     * @return the frame
     */
    private static TabListFrame<String> frame(int screenWidth, int slotWidth, List<MeasuredText<String>> serverHeader, List<MeasuredText<String>> serverFooter) {
        int nameWidth = slotWidth - 9 - 13;
        TabListLayout layout = TabListLayout.compute(new LayoutInput(screenWidth, 240, serverHeader.size() * 9, serverFooter.size() * 9, true, List.of(new RowWidths(nameWidth, 0, List.of())),
                List.of(), 0, new LayoutMetrics(48, 48, 24), 0));
        assertEquals(slotWidth, layout.slotWidth(), "the case's slot width");
        return new TabListFrame<>(screenWidth, layout, new TextScroll(0, 0), List.of(), List.of(), List.of(), null, serverHeader, serverFooter);
    }

    /**
     * One server line of the given width.
     *
     * @param width the line's width in pixels
     * @return the only line of a header or footer
     */
    private static List<MeasuredText<String>> line(int width) {
        return List.of(new MeasuredText<>("line", width));
    }

    /**
     * Bug: the bar drawn over the background or off the screen, or a wide footer left out
     */
    @Test
    void t506_scrollBarRightOfTheWidestPart() {
        TabListFrame<String> wideHeader = frame(427, 100, line(200), line(50));
        TabListFrame<String> wideFooter = frame(427, 100, line(50), line(220));
        TabListFrame<String> wideSlot = frame(427, 240, line(50), line(60));
        // The widest the server's lines may be: they are wrapped to it
        TabListFrame<String> narrowest = frame(320, 100, line(TabListLayout.availableWidth(320)), List.of());

        assertAll(() -> assertEquals(213 + 100 + 1, wideHeader.backgroundRight(), "wide header: backgroundRight"),
                () -> assertEquals(213 - 100 - 1, wideHeader.backgroundLeft(), "wide header: backgroundLeft"),
                () -> assertEquals(213 + 100 + 1 + 1, wideHeader.scrollBarLeft(), "wide header: scrollBarLeft"),
                () -> assertEquals(213 + 110 + 1, wideFooter.backgroundRight(), "wide footer: backgroundRight"),
                () -> assertEquals(213 + 120 + 1, wideSlot.backgroundRight(), "wide slot: backgroundRight"),
                // 160 + 270 / 2 + 1 + 1 = 297, and the bar is 6 px wide
                () -> assertEquals(303, narrowest.scrollBarLeft() + TabListLayout.SCROLL_BAR_WIDTH, "the bar's right edge on a 320 px screen"));
    }

    /**
     * Bug: the background drawn at another place than vanilla's when a width is odd
     */
    @Test
    void t507_oddWidthsRoundAsInVanilla() {
        TabListFrame<String> oddSlot = frame(320, 175, List.of(), List.of());
        TabListFrame<String> oddScreen = frame(427, 174, List.of(), List.of());

        // Each half is rounded down on its own: 175 / 2 = 87 and 427 / 2 = 213
        assertAll(() -> assertEquals(160 - 87 - 1, oddSlot.backgroundLeft(), "odd slot: backgroundLeft"), () -> assertEquals(160 + 87 + 1, oddSlot.backgroundRight(), "odd slot: backgroundRight"),
                () -> assertEquals(213 - 87 - 1, oddScreen.backgroundLeft(), "odd screen: backgroundLeft"),
                () -> assertEquals(213 + 87 + 1, oddScreen.backgroundRight(), "odd screen: backgroundRight"));
    }
}
