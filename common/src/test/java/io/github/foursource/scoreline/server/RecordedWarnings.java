package io.github.foursource.scoreline.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

/** Takes the warnings about API stats in place of the log, and keeps them for the test. */
final class RecordedWarnings implements BiConsumer<String, @Nullable Throwable> {
    /**
     * One warning.
     *
     * @param message its text
     * @param error the error it carries, or null for none
     */
    record Warning(String message, @Nullable Throwable error) {}

    /** Every warning so far, in order. */
    final List<Warning> all = new ArrayList<>();

    @Override
    public void accept(String message, @Nullable Throwable error) {
        all.add(new Warning(message, error));
    }

    /**
     * Asserts that exactly one warning was given and that it contains each given text.
     *
     * @param texts what the warning must name
     * @return the warning, for further checks
     */
    Warning assertOneNaming(String... texts) {
        assertEquals(1, all.size(), () -> "expected one warning, got " + all);
        Warning warning = all.getFirst();
        for (String text : texts) {
            assertTrue(warning.message().contains(text), () -> "the warning should name " + text + ": " + warning.message());
        }
        return warning;
    }

    /**
     * Asserts that exactly one warning was given and that it names a stat and, apart from the stat's ID, the mod it comes from.
     *
     * @param statId the stat's ID, which holds the mod's name too
     * @param mod the mod's ID
     * @return the warning, for further checks
     */
    Warning assertOneAboutStat(String statId, String mod) {
        Warning warning = assertOneNaming(statId);
        assertTrue(warning.message().replace(statId, "").contains(mod), () -> "the warning should name the mod " + mod + " besides the stat: " + warning.message());
        return warning;
    }
}
