package io.github.foursource.scoreline.api;

/** How a stat's value changes over time. History graphs need the difference: they show how much a counter grew, and what a gauge stood at. */
public enum StatKind {
    /** Only rises, such as completed quests. */
    COUNTER,
    /** Goes up and down, such as a balance. */
    GAUGE,
}
