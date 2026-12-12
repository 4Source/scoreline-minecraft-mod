package io.github.foursource.scoreline.client.ui.statpicker;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Where the parts of a stat picker's row go, with and without a heading above it.
 */
public class PickerRowLayoutTest {
    /**
     * Bug: a type in line with the items, the icon over the arrow, or a long name drawn over the column numbers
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
            assertEquals(180, row.columnsX(20));
            assertEquals(176, row.textRight(20));
            assertEquals(200, row.textRight(0), "no numbers");
        }
    }
}
