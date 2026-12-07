package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import net.minecraft.network.chat.Component;

public class SettingValueTextsTest {
    /**
     * Bug: a count without a unit passed to Component.translatable(null, …), which fails when the slider is drawn, or a unit left off
     */
    @Test
    void t428_integerWithAndWithoutUnit() {
        assertEquals(Component.translatable("scoreline.unit.milliseconds", 2000), SettingValueTexts.of(ServerSettings.REFRESH_INTERVAL, 2000));
        assertEquals(Component.literal("3"), SettingValueTexts.of(ServerSettings.BUDGET_CAPACITY, 3));
    }

    /**
     * Bug: a choice shown under another key, so the language file's name is not used
     */
    @Test
    void t429_choiceUsesItsValueKey() {
        EnumSetting<TestMode> mode = new EnumSetting<>("mode", TestMode.class, TestMode.FIRST, "v0.4");

        assertEquals(Component.translatable("scoreline.setting.mode.first"), SettingValueTexts.of(mode, TestMode.FIRST));
    }

    /** A choice that is no time format, so it has no example. */
    enum TestMode {
        FIRST
    }

    /**
     * Bug: an example written by hand into the language file, which drifts from what the format writes, or the example of another format or duration; the example back on the button, or one shown for
     * a setting without one
     */
    @Test
    void t455_timeFormatHasTheExampleItWrites() {
        assertEquals(Component.translatable("scoreline.setting.timeFormat.digital"), SettingValueTexts.of(ClientSettings.TIME_FORMAT, TimeFormat.DIGITAL));
        assertEquals(Optional.of("01:30:00"), SettingValueTexts.exampleOf(TimeFormat.DIGITAL));
        assertEquals(Optional.of("01 h 30 m 00 s"), SettingValueTexts.exampleOf(TimeFormat.LABELED));
        assertEquals(Optional.empty(), SettingValueTexts.exampleOf(true));
        assertEquals(Optional.empty(), SettingValueTexts.exampleOf(5));
    }
}
