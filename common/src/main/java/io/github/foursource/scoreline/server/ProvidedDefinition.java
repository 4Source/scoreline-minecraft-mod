package io.github.foursource.scoreline.server;

import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.net.wire.StatTarget;

/**
 * One stat definition of another mod while the server runs, with what has happened to it: whether it failed, and whether it was slow. Each gives one warning, not one per request. A new server start
 * makes new ones, so a definition that was switched off gets another chance then.
 */
public class ProvidedDefinition {
    /** The longest time one answer may take for all players together without a warning, in nanoseconds: 5 ms, a tenth of a game tick at the normal 20 ticks per second. */
    public static final long SLOW_NANOS = 5_000_000;

    /** The definition as the mod made it. */
    private final StatDefinition definition;
    /** What the stat is about, or {@code null} for a general stat. */
    private final @Nullable StatTarget target;
    /** Receives the warnings, each with the error that caused it, or {@code null}. */
    private final BiConsumer<String, @Nullable Throwable> warn;
    /** Whether the mod's code failed and is not called any more. */
    private boolean isSwitchedOff;
    /** Whether the warning about a slow answer was given. */
    private boolean slowWarnings;

    /**
     * Starts with the definition switched on.
     *
     * @param definition the definition
     * @param warn receives each warning, with the error that caused it, or {@code null}
     */
    public ProvidedDefinition(StatDefinition definition, BiConsumer<String, @Nullable Throwable> warn) {
        this.definition = definition;
        this.warn = warn;
        this.target = definition.about() == null ? null : StatTarget.of(definition.about());
    }

    /**
     * Returns the definition as the mod made it.
     *
     * @return the definition
     */
    public StatDefinition definition() {
        return definition;
    }

    /**
     * Returns what the stat is about.
     *
     * @return the target, or {@code null} for a general stat
     */
    public @Nullable StatTarget target() {
        return target;
    }

    /**
     * Tells whether the mod's code failed and must not be called any more.
     *
     * @return whether the definition is switched off
     */
    public boolean isSwitchedOff() {
        return isSwitchedOff;
    }

    /**
     * Switches the definition off until the server restarts, with all its stats, and warns. Does nothing if it is off already, so the first error is the one in the log.
     *
     * @param statId the ID of the stat that failed, for the warning; differs from the definition's ID for a stat about an object
     * @param error what the mod's code threw
     */
    public void switchOff(String statId, Throwable error) {
        if (!isSwitchedOff) {
            isSwitchedOff = true;
            warn.accept("Stat " + statId + " of the mod " + definition.id().getNamespace() + " failed and is switched off until the server restarts", error);
        }
    }

    /**
     * Warns the first time an answer took longer than {@link #SLOW_NANOS}. The stat keeps answering.
     *
     * @param statId the ID of the stat that was answered, for the warning
     * @param nanos how long it took for all players together, in nanoseconds
     */
    public void onAnswered(String statId, long nanos) {
        if (!slowWarnings && nanos > SLOW_NANOS) {
            slowWarnings = true;
            warn.accept("Provider of Stat " + statId + " of the mod " + definition.id().getNamespace() + " took " + nanos + "ns but expects to be faster than " + SLOW_NANOS + "ns", null);
        }
    }
}
