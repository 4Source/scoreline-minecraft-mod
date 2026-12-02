package io.github.foursource.scoreline.client.ui.tabview;

import java.util.Comparator;

/**
 * Vanilla's order of the TAB list, rule for rule, so Scoreline's list sorts exactly like the one it replaces.
 * <p>
 * The rules, each deciding only where the ones before it tie: the server-set tab-list order, higher first; spectators last; team name, players without a team first; profile name, ignoring case.
 */
public final class VanillaTabListOrder implements TabListOrder {
    /** Vanilla's order; it has no settings, so every instance sorts the same. */
    public VanillaTabListOrder() {}

    private static final Comparator<ListedPlayer> RULES = Comparator
            // Higher tab-list order first. Negated like vanilla rather than reversed: the negation overflows at Integer.MIN_VALUE,
            // which vanilla therefore lists first, and the list has to match vanilla's for every value a server can send.
            .comparingInt((ListedPlayer p) -> -p.tabListOrder())
            // Spectators last: false sorts before true.
            .thenComparing(ListedPlayer::isSpectator)
            // Team name, case-sensitive as in vanilla; "" (no team) sorts before every team name.
            .thenComparing(ListedPlayer::teamName)
            // Profile name, ignoring case, so "alex" comes before "Bob".
            .thenComparing(ListedPlayer::profileName, String::compareToIgnoreCase);

    @Override
    public int compare(ListedPlayer a, ListedPlayer b) {
        return RULES.compare(a, b);
    }
}
