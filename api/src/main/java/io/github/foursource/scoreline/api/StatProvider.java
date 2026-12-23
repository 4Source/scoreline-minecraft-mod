package io.github.foursource.scoreline.api;

import java.util.List;

/**
 * Lists the stats a mod adds to Scoreline. Implement it in a class with a public constructor without parameters, and name that class in
 * {@code META-INF/services/io.github.foursource.scoreline.api.StatProvider}.
 */
public interface StatProvider {
    /**
     * Lists the mod's stats. Scoreline calls this once each time a server starts, on the server thread, when the tags are loaded. A stat that is not in the list then cannot be shown until the next
     * start.
     *
     * @return the mod's stats; empty when it has none
     */
    List<StatDefinition> statDefinitions();
}
