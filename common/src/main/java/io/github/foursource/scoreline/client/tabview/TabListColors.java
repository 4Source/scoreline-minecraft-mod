package io.github.foursource.scoreline.client.tabview;

/**
 * The colours the list is drawn in, all as ARGB, so every colour comes from one place that a test can replace.
 * <p>
 * Only the rows' background changes: the game's reader applies the player's text-background setting to {@link #DEFAULT_ROW_BACKGROUND}. The others are fixed.
 *
 * @param rowBackground each row's background, after the player's text-background setting
 */
public record TabListColors(int rowBackground) {
    /** Each row's background before the player's text-background setting, as vanilla's list passes it to the setting. */
    public static final int DEFAULT_ROW_BACKGROUND = 0x20FFFFFF;
    /** Behind the whole list and the server's header and footer: half-transparent black, as in vanilla's list. */
    private static final int LIST_BACKGROUND = 0x80000000;
    /** White, as in vanilla's list. */
    private static final int TEXT = 0xFFFFFFFF;
    /** Faded white, as vanilla's list draws spectators' names. */
    private static final int SPECTATOR_TEXT = 0x90FFFFFF;
    /** Grey, Scoreline's own, for what is not a player's value. */
    private static final int SECONDARY = 0xFFAAAAAA;

    /**
     * The background behind the list and the server's header and footer.
     *
     * @return half-transparent black
     */
    public int listBackground() {
        return LIST_BACKGROUND;
    }

    /**
     * Names, stat values, scores and the server's header and footer.
     *
     * @return white
     */
    public int text() {
        return TEXT;
    }

    /**
     * Spectators' names.
     *
     * @return faded white
     */
    public int spectatorText() {
        return SPECTATOR_TEXT;
    }

    /**
     * The stat headers, the line below them and "+N more".
     *
     * @return grey
     */
    public int secondary() {
        return SECONDARY;
    }
}
