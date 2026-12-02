package io.github.foursource.scoreline.client.ui.tabview;

import org.jspecify.annotations.Nullable;

/**
 * Where a health objective's hearts go in one row of the TAB list, with vanilla's arithmetic, so the hearts look, squeeze and turn into text as in vanilla's list. The painter only places what this
 * says.
 * <p>
 * Health is counted in half hearts, as the objective's score is: 20 is ten full hearts. Hearts are numbered from 0 at the left.
 *
 * @param health the player's current health; decides the red hearts and the text
 * @param displayedHealth the health the hearts are drawn for, which follows {@code health} one second late; decides the containers and the flashing lost health
 * @param isBlinking whether the blinking overlay is shown in this frame
 * @param fullHearts how many hearts are drawn at least half; 0 when there is nothing to draw
 * @param slots how many heart containers are drawn, at least 10
 * @param spacing the distance from one heart to the next in pixels, at most {@link #HEART_SIZE}; closer when the hearts do not fit side by side
 */
public record HeartsLayout(int health, int displayedHealth, boolean isBlinking, int fullHearts, int slots, int spacing) {
    /** Vanilla's room for the hearts: 10 hearts of {@link #HEART_SIZE} pixels. */
    public static final int HEARTS_WIDTH = 90;
    /** The width and height of a heart sprite in pixels; also the widest spacing. */
    public static final int HEART_SIZE = 9;

    /** Half hearts in one heart. */
    private static final int HALF_HEARTS_PER_HEART = 2;
    /** Ten full hearts: the fewest containers drawn, and the health at which the text is fully green. */
    private static final int FULL_HEALTH = 20;
    /** Pixels of the room that vanilla keeps free of hearts. */
    private static final int ROOM_MARGIN = 4;
    /** Hearts from this one on are health above {@link #FULL_HEALTH} and get the absorbing sprites. */
    private static final int ABSORBING_FROM_HEART = 10;
    /** The widest spacing at which the hearts are too squeezed to read and the health is written as text instead. */
    private static final int TEXT_MAX_SPACING = 3;
    /** The alpha bits of an opaque ARGB colour. */
    private static final int OPAQUE = 0xFF000000;

    /**
     * Computes the layout for one row.
     *
     * @param health the player's current health in half hearts
     * @param displayedHealth the health the hearts are drawn for, in half hearts
     * @param isBlinking whether the blinking overlay is shown in this frame
     * @param width the room in pixels from after the gap to the column's right edge
     * @return the layout of this row's hearts
     */
    public static HeartsLayout of(int health, int displayedHealth, boolean isBlinking, int width) {
        int fullHearts = Math.ceilDiv(Math.max(health, displayedHealth), HALF_HEARTS_PER_HEART);
        int slots = Math.max(health, Math.max(displayedHealth, FULL_HEALTH)) / HALF_HEARTS_PER_HEART;
        int spacing = Math.min(Math.floorDiv(width - ROOM_MARGIN, slots), HEART_SIZE);
        return new HeartsLayout(health, displayedHealth, isBlinking, fullHearts, slots, spacing);
    }

    /**
     * Whether there is no heart to draw; vanilla then draws nothing, not even the containers.
     *
     * @return {@code true} when no heart is drawn at least half
     */
    public boolean isEmpty() {
        return fullHearts == 0;
    }

    /**
     * Whether the hearts are too squeezed to read, so the health is written as text ({@link #hearts()} in {@link #textColor()}) instead.
     *
     * @return {@code true} when the health is drawn as text
     */
    public boolean isText() {
        return spacing <= TEXT_MAX_SPACING;
    }

    /**
     * Where a heart goes.
     *
     * @param heart the heart, from 0 at the left
     * @return the heart's left edge in pixels from the room's left
     */
    public int heartX(int heart) {
        return heart * spacing;
    }

    /**
     * The container drawn behind every heart, from 0 to {@link #slots()}.
     *
     * @return the blinking container while the overlay is shown, else the plain one
     */
    public ListSprite container() {
        if (isBlinking) {
            return ListSprite.HEART_CONTAINER_BLINKING;
        }
        else {
            return ListSprite.HEART_CONTAINER;
        }
    }

    /**
     * The flashing white heart of lost health, drawn over the container and under {@link #healthSprite(int)}, so it shows only where the player no longer has health.
     *
     * @param heart the heart, from 0 at the left
     * @return the full or half white heart while the overlay is shown and the displayed health reaches this heart, else {@code null}
     */
    public @Nullable ListSprite lostSprite(int heart) {
        if (isBlinking) {
            // The half hearts up to and including the left half of this heart
            int halfHearts = heart * HALF_HEARTS_PER_HEART + 1;
            if (halfHearts < displayedHealth) {
                return ListSprite.HEART_FULL_BLINKING;
            }
            else if (halfHearts == displayedHealth) {
                return ListSprite.HEART_HALF_BLINKING;
            }
        }
        return null;
    }

    /**
     * The red heart of the player's current health, drawn last.
     *
     * @param heart the heart, from 0 at the left
     * @return the full or half heart where the health reaches this heart, from the 11th heart on the absorbing ones as in vanilla; {@code null} where it does not
     */
    public @Nullable ListSprite healthSprite(int heart) {
        // The half hearts up to and including the left half of this heart
        int halfHearts = heart * HALF_HEARTS_PER_HEART + 1;
        if (halfHearts < health) {
            return heart < ABSORBING_FROM_HEART ? ListSprite.HEART_FULL : ListSprite.HEART_ABSORBING_FULL_BLINKING;
        }
        else if (halfHearts == health) {
            return heart < ABSORBING_FROM_HEART ? ListSprite.HEART_HALF : ListSprite.HEART_ABSORBING_HALF_BLINKING;
        }
        return null;
    }

    /**
     * The health as written when {@link #isText()}.
     *
     * @return the health in hearts, with a half for an odd health
     */
    public float hearts() {
        return health / (float) HALF_HEARTS_PER_HEART;
    }

    /**
     * The color of the health text when {@link #isText()}.
     *
     * @return opaque ARGB, from red at no health to green at {@link #FULL_HEALTH} and above
     */
    public int textColor() {
        float fraction = Math.clamp(health / (float) FULL_HEALTH, 0.0F, 1.0F);
        int red = (int) ((1.0F - fraction) * 255.0F);
        int green = (int) (fraction * 255.0F);
        return OPAQUE | red << 16 | green << 8;
    }
}
