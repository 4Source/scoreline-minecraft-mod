package io.github.foursource.scoreline.client.ui.tabview;

/**
 * Where a text that is wider than its column starts, for one frame. A text holds at its start, moves left until its end shows, holds there and moves back, like vanilla's scrolling button labels.
 * <p>
 * All scrolling texts of a frame share one cycle, set by the longest of them: they start each movement together and share the holds, and a shorter text waits at its end or start until the longest one
 * gets there. The phase comes from the time itself, so the texts stay in step without any state.
 *
 * @param maxOverflow the largest overflow of all scrolling texts shown in this frame, in pixels
 * @param nowMillis the current time in milliseconds; any value, also negative
 */
public record TextScroll(int maxOverflow, long nowMillis) {
    /** How long a text holds at its start and at its end. */
    public static final long HOLD_MILLIS = 1500;

    /** How fast a text moves. */
    public static final int PIXELS_PER_SECOND = 25;

    /**
     * How far one text is moved to the left in this frame.
     *
     * @param overflow how many pixels the text is wider than its column; 0 or less for a text that fits
     * @return the shift to the left, from 0 to {@code overflow}, rounded down to whole pixels; 0 for a text that fits. An {@code overflow} larger than {@link #maxOverflow} counts as the maximum, so
     * the text still reaches its end.
     */
    public int offset(int overflow) {
        long travel = Math.max(overflow, this.maxOverflow) * 1000L / PIXELS_PER_SECOND;
        long cycle = 2 * (HOLD_MILLIS + travel);
        long phase = Math.floorMod(nowMillis, cycle);

        // How far the text has moved left since the first hold ended; negative while still holding.
        long forward = (phase - HOLD_MILLIS) * PIXELS_PER_SECOND / 1000;
        // Where the way back has got to: overflow or more until the way back starts, then falling.
        long back = Math.floorDiv(overflow * 1000L - (phase - 2 * HOLD_MILLIS - travel) * PIXELS_PER_SECOND, 1000);
        // On the way out forward is smaller, on the way back back is; both are limited to 0…overflow,
        // which gives the holds and the waiting.
        return (int) Math.max(0, Math.min(overflow, Math.min(forward, back)));
    }
}
