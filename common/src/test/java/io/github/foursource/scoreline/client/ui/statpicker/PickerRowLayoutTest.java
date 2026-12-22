package io.github.foursource.scoreline.client.ui.statpicker;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Where the parts of a stat picker's row go, with and without a heading above it.
 */
public class PickerRowLayoutTest {
    /**
     * Bug: a type in line with the items, the icon over the arrow, or a long name drawn over the mod's name
     */
    @Test
    void t584_typesAreIndentedToTheHeadingsName() {
        PickerRowLayout heading = new PickerRowLayout(10, 200, false);
        PickerRowLayout type = new PickerRowLayout(10, 200, true);

        assertEquals(10, heading.arrowX());
        assertEquals(26, heading.iconX());
        assertEquals(46, heading.textX());
        assertEquals(46, type.iconX(), "the type's icon below the heading's name");
        assertEquals(66, type.textX());
        assertEquals(45, type.typeSpriteX(), "the larger sprite centred on the icon's place");
        for (PickerRowLayout row : new PickerRowLayout[] { heading, type }) {
            assertEquals(180, row.labelX(20));
            assertEquals(176, row.textRight(20));
            assertEquals(200, row.textRight(0), "no label");
        }
    }

    /**
     * Bug: a long mod name that takes the stat's name's room, or runs into it; a short one given more room than it needs
     */
    @Test
    void t719_theModsNameGetsAtMostAThirdOfTheRow() {
        // 300 wide, so a third is 100
        PickerRowLayout row = new PickerRowLayout(10, 310, false);
        int third = row.labelWidth(100);
        int tooLong = row.labelWidth(150);

        assertAll(() -> assertEquals(0, row.labelWidth(0), "no name"), () -> assertEquals(60, row.labelWidth(60), "a short name: its own width"), () -> assertEquals(100, third, "a third"),
                () -> assertEquals(100, tooLong, "more than a third: a third"), () -> assertEquals(310, row.textRight(0), "no name: the whole row"),
                () -> assertEquals(206, row.textRight(tooLong), "the text ends a gap before the label"), () -> assertEquals(310, row.labelX(tooLong) + tooLong, "the label ends at the right end"),
                () -> assertEquals(310, row.labelX(60) + 60, "a short label too"));
    }
}
