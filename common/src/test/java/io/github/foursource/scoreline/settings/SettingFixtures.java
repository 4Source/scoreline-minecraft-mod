package io.github.foursource.scoreline.settings;

import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;

/**
 * The settings the tests of this package share, named as in the plan's test table: {@code B}, {@code I}, {@code S} and {@code E}.
 */
final class SettingFixtures {
    /** A boolean, on by default. */
    static final BooleanSetting B = new BooleanSetting("flag", true, "v0.4");

    /** An int from 1 to 60 in steps of 1, 2 by default. */
    static final IntegerSetting I = new IntegerSetting("interval", 2, 1, 60, 1, "scoreline.unit.seconds", "v0.4");

    /** An int from 0 to 100 in steps of 5, 10 by default. */
    static final IntegerSetting S = new IntegerSetting("stepped", 10, 0, 100, 5, "scoreline.unit.seconds", "v0.4");

    /** An enum whose second constant has an underscore, {@code FIRST} by default. */
    static final EnumSetting<TestMode> E = new EnumSetting<>("mode", TestMode.class, TestMode.FIRST, "v0.4");

    /** The choices of {@link #E}. */
    enum TestMode {
        FIRST, SECOND_ONE
    }

    private SettingFixtures() {}
}
