package io.github.foursource.scoreline.client.ui.tabview;

/**
 * How the list's scoreboard objective is drawn.
 */
public enum ObjectiveKind {
    /** No objective in the list slot. */
    NONE,
    /** Health as hearts, in vanilla's fixed 90 px. */
    HEARTS,
    /** A number, in the objective's number format. */
    INTEGER,
}
