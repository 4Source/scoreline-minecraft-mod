package io.github.foursource.scoreline.client.ui.tabview;

/**
 * What a row shows in the objective's column: nothing, a number objective's value, or a health objective's hearts.
 * <p>
 * {@link TabListState} decides it per player; the painter draws it where the layout puts the column.
 *
 * @param <T> the type of the texts the game draws
 */
public sealed interface ObjectiveCell<T> {
    /** The pixel vanilla's list leaves between the widest name and the objective; counted in the objective's width. */
    int GAP = 1;

    /**
     * The pixels the layout reserves for this cell.
     *
     * @return the width in scaled GUI pixels, {@link #GAP} included; 0 for an empty cell
     */
    int width();

    /**
     * The empty cell, shared by every row without an objective, so such a row allocates nothing.
     *
     * @param <T> the type of the texts the game draws
     * @return the one empty cell
     */
    @SuppressWarnings("unchecked")
    static <T> ObjectiveCell<T> empty() {
        // Safe: Empty holds no T, so one instance fits every T
        return (ObjectiveCell<T>) Empty.INSTANCE;
    }

    /**
     * No objective: none is shown, the player is a spectator, or the player has no score or a blank one.
     *
     * @param <T> the type of the texts the game draws
     */
    record Empty<T>() implements ObjectiveCell<T> {
        private static final Empty<?> INSTANCE = new Empty<>();

        @Override
        public int width() {
            return 0;
        }
    }

    /**
     * A number objective's value, right after the widest name as in vanilla's list.
     *
     * @param <T> the type of the texts the game draws
     * @param text the formatted score
     * @param leadWidth what vanilla leaves before the value: {@link #GAP} and a space
     */
    record Score<T>(MeasuredText<T> text, int leadWidth) implements ObjectiveCell<T> {

        @Override
        public int width() {
            return leadWidth + text.width();
        }
    }

    /**
     * A health objective's hearts. The column is always as wide as vanilla's ten hearts; how they fit into it is {@link HeartsLayout}'s.
     *
     * @param <T> the type of the texts the game draws
     * @param health the current health, in half hearts
     * @param displayedHealth the health the hearts are drawn for, which follows the real health one second late (the player's {@link HealthBlink})
     * @param isBlinking whether the hearts are in the visible part of a blink
     */
    record Hearts<T>(int health, int displayedHealth, boolean isBlinking) implements ObjectiveCell<T> {

        @Override
        public int width() {
            return GAP + HeartsLayout.HEARTS_WIDTH;
        }

    }
}
