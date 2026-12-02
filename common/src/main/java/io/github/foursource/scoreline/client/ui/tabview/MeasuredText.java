package io.github.foursource.scoreline.client.ui.tabview;

/**
 * A text and its width in the game's font.
 *
 * @param <T> the type of the texts the game draws: {@code FormattedCharSequence} in the game, {@code String} in tests and benchmarks, so texts reach the drawing without Scoreline's classes knowing
 * Minecraft
 * @param text the text, as the game draws it
 * @param width the text's width in scaled GUI pixels
 */
public record MeasuredText<T>(T text, int width) {

}
