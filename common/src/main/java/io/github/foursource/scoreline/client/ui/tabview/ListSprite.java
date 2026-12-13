package io.github.foursource.scoreline.client.ui.tabview;

/**
 * The sprites the TAB list draws, the same vanilla's player list and scrolling lists use and named after them. Plain Java: each one only knows its path in vanilla's GUI atlas, which the drawing code
 * turns into the game's identifier.
 */
public enum ListSprite {
    /** No latency known yet. */
    PING_UNKNOWN("icon/ping_unknown"),
    /** The best connection: 5 bars. */
    PING_5("icon/ping_5"),
    /** 4 bars. */
    PING_4("icon/ping_4"),
    /** 3 bars. */
    PING_3("icon/ping_3"),
    /** 2 bars. */
    PING_2("icon/ping_2"),
    /** The worst connection: 1 bar. */
    PING_1("icon/ping_1"),

    /** The empty heart behind every heart. */
    HEART_CONTAINER("hud/heart/container"),
    /** The empty heart while the hearts blink. */
    HEART_CONTAINER_BLINKING("hud/heart/container_blinking"),
    /** A full red heart of current health. */
    HEART_FULL("hud/heart/full"),
    /** A half red heart of current health. */
    HEART_HALF("hud/heart/half"),
    /** A full white heart of lost health, while the hearts blink. */
    HEART_FULL_BLINKING("hud/heart/full_blinking"),
    /** A half white heart of lost health, while the hearts blink. */
    HEART_HALF_BLINKING("hud/heart/half_blinking"),
    /** A full heart of health above 20, from the 11th heart on. */
    HEART_ABSORBING_FULL_BLINKING("hud/heart/absorbing_full_blinking"),
    /** A half heart of health above 20, from the 11th heart on. */
    HEART_ABSORBING_HALF_BLINKING("hud/heart/absorbing_half_blinking"),

    /** The scroll bar's handle, as in vanilla's scrolling lists. */
    SCROLLER("widget/scroller"),
    /** The scroll bar's track, behind the handle. */
    SCROLLER_BACKGROUND("widget/scroller_background");

    /** Below this latency the connection shows {@link #PING_5}. */
    private static final int PING_5_BELOW_MILLIS = 150;
    /** Below this latency the connection shows {@link #PING_4}. */
    private static final int PING_4_BELOW_MILLIS = 300;
    /** Below this latency the connection shows {@link #PING_3}. */
    private static final int PING_3_BELOW_MILLIS = 600;
    /** Below this latency the connection shows {@link #PING_2}; from here on {@link #PING_1}. */
    private static final int PING_2_BELOW_MILLIS = 1000;

    private final String path;

    ListSprite(String path) {
        this.path = path;
    }

    /**
     * The sprite's path in vanilla's GUI atlas, without the namespace.
     *
     * @return the path, for example {@code icon/ping_5}
     */
    public String path() {
        return path;
    }

    /**
     * The ping icon for a player's latency, with vanilla's thresholds.
     *
     * @param latencyMillis the latency the server reports; negative while it is not known
     * @return {@link #PING_UNKNOWN} for a negative latency, else from {@link #PING_5} for the fastest to {@link #PING_1} for the slowest
     */
    public static ListSprite forPing(int latencyMillis) {
        if (latencyMillis < 0) {
            return PING_UNKNOWN;
        }
        else if (latencyMillis < PING_5_BELOW_MILLIS) {
            return PING_5;
        }
        else if (latencyMillis < PING_4_BELOW_MILLIS) {
            return PING_4;
        }
        else if (latencyMillis < PING_3_BELOW_MILLIS) {
            return PING_3;
        }
        else if (latencyMillis < PING_2_BELOW_MILLIS) {
            return PING_2;
        }
        else {
            return PING_1;
        }
    }
}
