package io.github.foursource.scoreline.client.ui.statpicker;

/**
 * Where the parts of a stat picker's row go across it: from the left the arrow, the icon and the text, at the right end the column numbers. Below a heading, icon and text start further right, so a
 * stat's type is not mistaken for an item. The screen centres them on the row's height.
 *
 * @param left the first x of the row's content
 * @param right the first x right of the row's content
 * @param isUnderHeading whether the row belongs to the heading above it
 */
public record PickerRowLayout(int left, int right, boolean isUnderHeading) {
    /** The height of a row: an icon with vanilla's padding above and below it. */
    public static final int ROW_HEIGHT = 20;
    /** The width and height of a heading's arrow. */
    public static final int ARROW_SIZE = 12;
    /** The width and height of an item's icon, as vanilla draws items. */
    public static final int ICON_SIZE = 16;
    /** The width and height of a stat type's sprite. Larger than an icon, as the sprite has an empty edge. */
    public static final int TYPE_SPRITE_SIZE = 18;
    /** The space between two parts. */
    public static final int GAP = 4;

    /**
     * Where a heading's arrow goes.
     *
     * @return the arrow's first x
     */
    public int arrowX() {
        return left;
    }

    /**
     * Where the icon goes; below a heading, where the heading's text starts.
     *
     * @return the icon's first x
     */
    public int iconX() {
        int headingIconX = left + ARROW_SIZE + GAP;
        return isUnderHeading ? headingIconX + ICON_SIZE + GAP : headingIconX;
    }

    /**
     * Where the sprite of a stat's type goes, so its middle is that of the icon's place.
     *
     * @return the sprite's first x
     */
    public int typeSpriteX() {
        return iconX() - (TYPE_SPRITE_SIZE - ICON_SIZE) / 2;
    }

    /**
     * Where the text starts, the same with and without an icon, so the texts stay in line.
     *
     * @return the text's first x
     */
    public int textX() {
        return iconX() + ICON_SIZE + GAP;
    }

    /**
     * Where the column numbers start, so they end at the row's right end.
     *
     * @param columnsWidth the width of the numbers as text; 0 for none
     * @return the numbers' first x
     */
    public int columnsX(int columnsWidth) {
        return right - columnsWidth;
    }

    /**
     * Where the text has to end, so a long one does not run into the column numbers.
     *
     * @param columnsWidth the width of the numbers as text; 0 for none
     * @return the first x right of the text's room
     */
    public int textRight(int columnsWidth) {
        return columnsWidth == 0 ? right : columnsX(columnsWidth) - GAP;
    }
}
