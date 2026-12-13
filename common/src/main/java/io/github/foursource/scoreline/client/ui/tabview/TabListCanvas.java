package io.github.foursource.scoreline.client.ui.tabview;

import java.util.UUID;

/**
 * What the list is drawn on, and nothing else: each method is one drawing call, so it holds no rule a test would miss.
 * <p>
 * {@link TabListPainter} calls only these. The game's implementation passes each call to Minecraft; tests record the calls. Texts come made and measured from {@link TabListTexts}, so the canvas
 * measures nothing. All positions are in scaled GUI pixels.
 *
 * @param <T> the type of the texts the game draws
 */
public interface TabListCanvas<T> {
    /**
     * Draws everything after this call above everything before it, without comparing the two. Within a layer, Minecraft compares each element with all earlier ones to find those it covers, so large
     * layers are slow; each layer costs draw calls of its own, so many small ones are too.
     */
    void startLayer();

    /**
     * Fills a rectangle.
     *
     * @param left the left edge, inclusive
     * @param top the top edge, inclusive
     * @param right the right edge, exclusive
     * @param bottom the bottom edge, exclusive
     * @param color the colour as ARGB
     */
    void fill(int left, int top, int right, int bottom, int color);

    /**
     * Draws a line one pixel high.
     *
     * @param left the first pixel, inclusive
     * @param right the last pixel, inclusive
     * @param y the line's row
     * @param color the colour as ARGB
     */
    void horizontalLine(int left, int right, int y, int color);

    /**
     * Draws a text in the game's font, as vanilla's list draws its texts.
     *
     * @param text the text
     * @param x the left edge of the text
     * @param y the top of the text
     * @param color the colour as ARGB
     */
    void text(T text, int x, int y, int color);

    /**
     * Draws one of the list's sprites, scaled to the given size.
     *
     * @param sprite the sprite
     * @param x the left edge
     * @param y the top edge
     * @param width the width to draw it at
     * @param height the height to draw it at
     */
    void drawSprite(ListSprite sprite, int x, int y, int width, int height);

    /**
     * Draws a player's head, 8 × 8 pixels, as vanilla's list does; nothing when the game no longer knows the player.
     *
     * @param player the player's UUID
     * @param x the left edge
     * @param y the top edge
     */
    void drawHead(UUID player, int x, int y);

    /**
     * Draws an item's icon, 8 × 8 pixels.
     *
     * @param itemId the item's ID, for example {@code minecraft:diamond_ore}
     * @param x the icon's left edge
     * @param y the icon's top edge
     */
    void drawItem(String itemId, int x, int y);

    /**
     * Clips everything drawn until {@link #disableScissor()} to a rectangle.
     *
     * @param left the left edge, inclusive
     * @param top the top edge, inclusive
     * @param right the right edge, exclusive
     * @param bottom the bottom edge, exclusive
     */
    void enableScissor(int left, int top, int right, int bottom);

    /** Ends the clipping of the last {@link #enableScissor(int, int, int, int)}. */
    void disableScissor();
}
