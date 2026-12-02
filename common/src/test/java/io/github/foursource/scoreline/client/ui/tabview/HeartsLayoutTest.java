package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class HeartsLayoutTest {
    private static final int WIDTH = HeartsLayout.HEARTS_WIDTH;

    /**
     * Bug: the squeeze computed from the wrong count, or the first heart's position off
     */
    @Test
    void t316_fullHealthFillsTenHearts() {
        HeartsLayout layout = HeartsLayout.of(20, 20, false, WIDTH);
        assertAll(() -> assertEquals(90, WIDTH, "HEARTS_WIDTH"), () -> assertEquals(10, layout.fullHearts(), "fullHearts"), () -> assertEquals(10, layout.slots(), "slots"),
                () -> assertEquals(8, layout.spacing(), "spacing (90 - 4) / 10"), () -> assertEquals(0, layout.heartX(0), "heartX(0)"), () -> assertEquals(24, layout.heartX(3), "heartX(3)"),
                () -> assertEquals(ListSprite.HEART_CONTAINER, layout.container(), "container"), () -> assertFalse(layout.isEmpty(), "isEmpty"), () -> assertFalse(layout.isText(), "isText"));
        for (int heart = 0; heart < 10; heart++) {
            int h = heart;
            assertAll(() -> assertEquals(ListSprite.HEART_FULL, layout.healthSprite(h), "healthSprite(" + h + ")"), () -> assertNull(layout.lostSprite(h), "lostSprite(" + h + ")"));
        }
    }

    /**
     * Bug: a half heart drawn full or left out, or a full heart too many
     */
    @Test
    void t317_oddHealthEndsInHalfHeart() {
        HeartsLayout layout = HeartsLayout.of(7, 7, false, WIDTH);
        assertAll(() -> assertEquals(4, layout.fullHearts(), "fullHearts"), () -> assertEquals(10, layout.slots(), "slots"));
        for (int heart = 0; heart < 10; heart++) {
            ListSprite expected = heart < 3 ? ListSprite.HEART_FULL : heart == 3 ? ListSprite.HEART_HALF : null;
            assertEquals(expected, layout.healthSprite(heart), "healthSprite(" + heart + ")");
        }
    }

    /**
     * Bug: lost health not flashing, flashing between blinks, or the half heart of lost health missing
     */
    @Test
    void t318_lostHealthFlashesWhileBlinking() {
        HeartsLayout blinking = HeartsLayout.of(14, 20, true, WIDTH);
        assertAll(() -> assertEquals(10, blinking.fullHearts(), "fullHearts"), () -> assertEquals(ListSprite.HEART_CONTAINER_BLINKING, blinking.container(), "container"));
        for (int heart = 0; heart < 10; heart++) {
            int h = heart;
            ListSprite health = heart < 7 ? ListSprite.HEART_FULL : null;
            assertAll(() -> assertEquals(ListSprite.HEART_FULL_BLINKING, blinking.lostSprite(h), "lostSprite(" + h + ")"),
                    () -> assertEquals(health, blinking.healthSprite(h), "healthSprite(" + h + ")"));
        }

        HeartsLayout halfLost = HeartsLayout.of(14, 19, true, WIDTH);
        assertAll(() -> assertEquals(ListSprite.HEART_FULL_BLINKING, halfLost.lostSprite(8), "displayed 19, lostSprite(8)"),
                () -> assertEquals(ListSprite.HEART_HALF_BLINKING, halfLost.lostSprite(9), "displayed 19, lostSprite(9)"));

        HeartsLayout between = HeartsLayout.of(14, 20, false, WIDTH);
        assertEquals(ListSprite.HEART_CONTAINER, between.container(), "not blinking, container");
        for (int heart = 0; heart < 10; heart++) {
            assertNull(between.lostSprite(heart), "not blinking, lostSprite(" + heart + ")");
        }
    }

    /**
     * Bug: hearts above 10 drawn as normal ones, the absorbing switch at the wrong heart, or hearts spread wider than 9 px
     */
    @Test
    void t319_heartsAboveTenAbsorb() {
        HeartsLayout layout = HeartsLayout.of(29, 29, false, WIDTH);
        assertAll(() -> assertEquals(14, layout.slots(), "slots 29 / 2 rounded down"), () -> assertEquals(6, layout.spacing(), "spacing 86 / 14"),
                () -> assertEquals(15, layout.fullHearts(), "fullHearts"), () -> assertEquals(ListSprite.HEART_FULL, layout.healthSprite(9), "healthSprite(9)"),
                () -> assertEquals(ListSprite.HEART_ABSORBING_FULL_BLINKING, layout.healthSprite(10), "healthSprite(10)"),
                () -> assertEquals(ListSprite.HEART_ABSORBING_HALF_BLINKING, layout.healthSprite(14), "healthSprite(14)"),
                () -> assertEquals(ListSprite.HEART_ABSORBING_HALF_BLINKING, HeartsLayout.of(21, 21, false, WIDTH).healthSprite(10), "health 21, healthSprite(10)"),
                () -> assertEquals(9, HeartsLayout.of(29, 29, false, 200).spacing(), "width 200, spacing"));
    }

    /**
     * Bug: the switch to text off by one, or the colour not clamped above 20
     */
    @Test
    void t320_narrowRoomTurnsIntoText() {
        HeartsLayout narrow = HeartsLayout.of(20, 20, false, 40);
        HeartsLayout justWide = HeartsLayout.of(20, 20, false, 44);
        HeartsLayout half = HeartsLayout.of(10, 10, false, WIDTH);
        int halfColor = 0xFF000000 | (int) (0.5F * 255.0F) << 16 | (int) (0.5F * 255.0F) << 8;
        assertAll(() -> assertEquals(3, narrow.spacing(), "width 40, spacing 36 / 10"), () -> assertTrue(narrow.isText(), "width 40, isText"),
                () -> assertEquals(4, justWide.spacing(), "width 44, spacing"), () -> assertFalse(justWide.isText(), "width 44, isText"), () -> assertEquals(5.0F, half.hearts(), "health 10, hearts"),
                () -> assertEquals(halfColor, half.textColor(), "health 10, textColor"), () -> assertEquals(0xFF00FF00, HeartsLayout.of(30, 30, false, WIDTH).textColor(), "health 30, textColor"));
    }

    /**
     * Bug: nothing drawn while the lost health still blinks, or hearts drawn for a dead player after the blink
     */
    @Test
    void t321_emptyOnlyWhenNothingLeftToShow() {
        HeartsLayout dead = HeartsLayout.of(0, 0, false, WIDTH);
        HeartsLayout dying = HeartsLayout.of(0, 2, true, WIDTH);
        assertAll(() -> assertTrue(dead.isEmpty(), "health 0, displayed 0, isEmpty"), () -> assertFalse(dying.isEmpty(), "health 0, displayed 2, isEmpty"),
                () -> assertEquals(1, dying.fullHearts(), "health 0, displayed 2, fullHearts"));
    }
}
