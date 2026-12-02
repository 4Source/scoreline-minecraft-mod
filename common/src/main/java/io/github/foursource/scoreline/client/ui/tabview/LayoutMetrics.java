package io.github.foursource.scoreline.client.ui.tabview;

/**
 * Widths in pixels that depend on the game's font, measured by the view and passed in, so the layout needs no font.
 *
 * @param minNameWidth how narrow names may get when the list does not fit the screen: about eight characters. A name narrower than this keeps its width; this is a floor for shrinking, not a minimum
 * width
 * @param minStatWidth the least width of a stat column at its normal width: about eight characters, so short values do not make a column narrower than its header can be read in
 * @param narrowStatWidth how narrow a stat column may get when the list does not fit the screen, unless its widest value is wider: about four characters
 */
public record LayoutMetrics(int minNameWidth, int minStatWidth, int narrowStatWidth) {

}
