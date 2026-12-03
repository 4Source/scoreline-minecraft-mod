package io.github.foursource.scoreline.settings;

import static io.github.foursource.scoreline.settings.SettingFixtures.E;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.settings.SettingFixtures.TestMode;

public class EnumSettingTest {
    /**
     * Bug: the choice's key built from {@code toString()} or in upper case, so the screen shows a raw key
     */
    @Test
    void t395_valueKeyInLowerCase() {
        assertEquals("scoreline.setting.mode.second_one", E.valueKey(TestMode.SECOND_ONE));
    }
}
