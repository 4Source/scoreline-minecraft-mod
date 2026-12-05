package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
     * Bug: an example written by hand into the language file, which drifts from what the format writes, or the example of another format or duration
     */
    @Test
    void t455_timeFormatShowsTheExampleItWrites() {
        assertEquals(Component.translatable(SettingValueTexts.CHOICE_WITH_EXAMPLE_KEY, Component.translatable("scoreline.setting.timeFormat.digital"), "01:30:00"),
                SettingValueTexts.of(ClientSettings.TIME_FORMAT, TimeFormat.DIGITAL));
        assertEquals(Component.translatable(SettingValueTexts.CHOICE_WITH_EXAMPLE_KEY, Component.translatable("scoreline.setting.timeFormat.labeled"), "01 h 30 m 00 s"),
                SettingValueTexts.of(ClientSettings.TIME_FORMAT, TimeFormat.LABELED));
    }
}
