package io.github.foursource.scoreline.client.ui.tabview;

import java.util.Comparator;

/**
 * The orders the TAB list can show its players in, as constants: a player that compares lower is listed earlier.
 * <p>
 * The view is given one of them, so another order can be offered without changing the drawing code. Each order also has a named method, so the benchmark rule can follow it from the frame: the sort
 * calls the comparator from the JDK, where the rule loses the call. Plain Java.
 */
public final class TabListOrder {
    /** Vanilla's order, so Scoreline's list sorts exactly like the one it replaces; see {@link #compareVanilla}. */
    public static final Comparator<PlayerEntry<?>> VANILLA = TabListOrder::compareVanilla;

    /** Vanilla's rules, each deciding only where the ones before it tie. */
    private static final Comparator<PlayerEntry<?>> VANILLA_RULES = Comparator
            // Higher tab-list order first. Negated like vanilla rather than reversed: the negation overflows at Integer.MIN_VALUE,
            // which vanilla therefore lists first, and the list has to match vanilla's for every value a server can send.
            .comparingInt((PlayerEntry<?> p) -> -p.tabListOrder())
            // Spectators last: false sorts before true.
            .thenComparing(PlayerEntry::isSpectator)
            // Team name, case-sensitive as in vanilla; "" (no team) sorts before every team name.
            .thenComparing(PlayerEntry::teamName)
            // Profile name, ignoring case, so "alex" comes before "Bob".
            .thenComparing(PlayerEntry::profileName, String::compareToIgnoreCase);

    /** Not instantiated: a holder of the orders. */
    private TabListOrder() {}

    /**
     * Compares two players by vanilla's rules: the server-set tab-list order, higher first; spectators last; team name, players without a team first; profile name, ignoring case.
     *
     * @param a the first player
     * @param b the second player
     * @return negative if {@code a} is listed before {@code b}, positive if after, 0 if vanilla's rules do not tell them apart
     */
    public static int compareVanilla(PlayerEntry<?> a, PlayerEntry<?> b) {
        return VANILLA_RULES.compare(a, b);
    }
}
