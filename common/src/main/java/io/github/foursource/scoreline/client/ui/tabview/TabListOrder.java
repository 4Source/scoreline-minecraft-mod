package io.github.foursource.scoreline.client.ui.tabview;

import java.util.Comparator;

/**
 * The order the TAB list shows its players in: a player that compares lower is listed earlier.
 * <p>
 * The view is given one, so another order can be offered without changing the drawing code.
 */
public interface TabListOrder extends Comparator<ListedPlayer> {

}
