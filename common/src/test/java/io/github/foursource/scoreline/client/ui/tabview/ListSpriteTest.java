package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class ListSpriteTest {
    /**
     * Bug: a threshold off by one, the unknown ping shown as the best, or a sprite path that draws the missing texture
     */
    @Test
    void t322_pathsAndPingThresholds() {
        assertAll(() -> assertEquals("icon/ping_5", ListSprite.PING_5.path(), "PING_5 path"),
                () -> assertEquals("hud/heart/absorbing_half_blinking", ListSprite.HEART_ABSORBING_HALF_BLINKING.path(), "HEART_ABSORBING_HALF_BLINKING path"),
                () -> assertEquals("widget/scroller", ListSprite.SCROLLER.path(), "SCROLLER path"),
                () -> assertEquals("widget/scroller_background", ListSprite.SCROLLER_BACKGROUND.path(), "SCROLLER_BACKGROUND path"),
                () -> assertEquals(ListSprite.PING_UNKNOWN, ListSprite.forPing(-1), "-1"), () -> assertEquals(ListSprite.PING_5, ListSprite.forPing(0), "0"),
                () -> assertEquals(ListSprite.PING_5, ListSprite.forPing(149), "149"), () -> assertEquals(ListSprite.PING_4, ListSprite.forPing(150), "150"),
                () -> assertEquals(ListSprite.PING_4, ListSprite.forPing(299), "299"), () -> assertEquals(ListSprite.PING_3, ListSprite.forPing(300), "300"),
                () -> assertEquals(ListSprite.PING_3, ListSprite.forPing(599), "599"), () -> assertEquals(ListSprite.PING_2, ListSprite.forPing(600), "600"),
                () -> assertEquals(ListSprite.PING_2, ListSprite.forPing(999), "999"), () -> assertEquals(ListSprite.PING_1, ListSprite.forPing(1000), "1000"),
                () -> assertEquals(ListSprite.PING_1, ListSprite.forPing(Integer.MAX_VALUE), "Integer.MAX_VALUE"));
    }
}
