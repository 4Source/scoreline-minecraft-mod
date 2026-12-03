package io.github.foursource.scoreline.settings;

import static io.github.foursource.scoreline.settings.SettingFixtures.I;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonPrimitive;

import io.github.foursource.scoreline.settings.Setting.IntegerSetting;

public class IntegerSettingTest {
    private static final String UNIT = "scoreline.unit.seconds";

    /**
     * Bug: a definition whose default is not allowed, a step of 0 (division by zero later), a range the step does not divide, or a valid one rejected
     */
    @Test
    void t363_definitionValidated() {
        assertAll(
                // Default below the minimum
                () -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 0, 1, 60, 1, UNIT, "v0.4")),
                // Default above the maximum
                () -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 61, 1, 60, 1, UNIT, "v0.4")),
                // Minimum above the maximum
                () -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 5, 10, 1, 1, UNIT, "v0.4")),
                // Step of 0
                () -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 10, 0, 100, 0, UNIT, "v0.4")),
                // The step does not divide the range
                () -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 10, 0, 99, 5, UNIT, "v0.4")),
                // The default lies between two steps
                () -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 12, 0, 100, 5, UNIT, "v0.4")),
                // Valid definitions, built here rather than in a shared constant so that a mutated constructor runs.
                // An odd minimum, so that max + min or default + min would not be a multiple of the step.
                // The default at the minimum
                () -> assertDoesNotThrow(() -> new IntegerSetting("x", 1, 1, 11, 5, UNIT, "v0.4")),
                // The default at the maximum
                () -> assertDoesNotThrow(() -> new IntegerSetting("x", 11, 1, 11, 5, UNIT, "v0.4")),
                // The default on a step in between
                () -> assertDoesNotThrow(() -> new IntegerSetting("x", 6, 1, 11, 5, UNIT, "v0.4")),
                // A step of 1
                () -> assertDoesNotThrow(() -> new IntegerSetting("x", 1, 1, 2, 1, UNIT, "v0.4")));
    }

    /**
     * Bug: keys built differently from the language file's
     */
    @Test
    void t364_translationKeys() {
        assertEquals("scoreline.setting.interval", I.nameKey());
        assertEquals("scoreline.setting.interval.description", I.descriptionKey());
    }

    /**
     * Bug: getAsBigDecimal's NumberFormatException escaping read for a number primitive built in code
     */
    @Test
    void t412_notANumberGivesDefault() {
        for (double value : new double[] { Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY }) {
            List<String> warnings = new ArrayList<>();

            assertEquals(2, I.read(new JsonPrimitive(value), warnings::add), "value " + value);
            assertEquals(1, warnings.size(), "warnings for " + value);
        }
    }

    /**
     * Bug: a count forced to carry a unit, or an empty key accepted that the screen and the translation test then look up
     */
    @Test
    void t419_unitIsOptionalButNeverBlank() {
        IntegerSetting count = assertDoesNotThrow(() -> new IntegerSetting("x", 1, 1, 10, 1, null, "v0.4"));
        assertEquals(null, count.unitKey());

        assertAll(() -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 1, 1, 10, 1, "", "v0.4")),
                () -> assertThrows(IllegalArgumentException.class, () -> new IntegerSetting("x", 1, 1, 10, 1, " ", "v0.4")));
    }
}
