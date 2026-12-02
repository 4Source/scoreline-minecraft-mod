package io.github.foursource.scoreline.client.ui.tabview;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Everything one frame of the list reads from the game, for {@link TabListState#decideFrame(FrameInput)}. All sizes are in scaled GUI pixels.
 *
 * @param <T> the type of the texts the game draws
 * @param screenWidth the width of the GUI drawing area
 * @param screenHeight the height of the GUI drawing area
 * @param serverHeader the server's header text, already wrapped into lines; empty when the server sent none
 * @param serverFooter the server's footer text, already wrapped into lines; empty when the server sent none
 * @param showHeads whether rows start with the player's head; vanilla shows heads only on online-mode servers
 * @param objectiveKind how the objective in the list slot is drawn
 * @param objectiveHeader the objective's display name as the heading of its column, measured; null without an objective or when the server set no display name
 * @param players every listed player, in the client's order; {@link TabListState} sorts a copy
 * @param texts makes and measures the texts Scoreline adds: stat values, "–" and the stat headers
 * @param metrics the font-dependent widths the layout shrinks to
 * @param spaceWidth the width of a space, which vanilla leaves before a number objective's value
 * @param nowMillis the current time in milliseconds, for the scrolling of text that does not fit
 * @param tick the HUD's tick counter, for the hearts' blinking
 */
public record FrameInput<T>(int screenWidth, int screenHeight, List<MeasuredText<T>> serverHeader, List<MeasuredText<T>> serverFooter, boolean showHeads, ObjectiveKind objectiveKind,
        @Nullable MeasuredText<T> objectiveHeader, List<PlayerEntry<T>> players, TabListTexts<T> texts, LayoutMetrics metrics, int spaceWidth, long nowMillis, long tick) {

}
