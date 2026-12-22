package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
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

    /**
     * Bug: the button showing a key, a blank, or a crash for a removed mod's stat
     */
    @Test
    void t530_statNamedAsItsHeaderOrNoneOrItsId() {
        StatColumn diamondOreMined = new StatColumn("minecraft.mined:minecraft.diamond_ore", new StatText("block.minecraft.diamond_ore", null), new StatText("stat_type.minecraft.mined", null),
                "minecraft:diamond_ore", ValueFormat.of(Form.NUMBER), "minecraft", "minecraft");
        // Knows one stat only, as a game without the mod that added the other
        Function<String, Optional<StatColumn>> lookUp = knowing(diamondOreMined);

        assertEquals(Component.translatable("scoreline.picker.none"), SettingValueTexts.ofStat("", lookUp));
        assertEquals(Component.literal("minecraft.mined:somemod.ore"), SettingValueTexts.ofStat("minecraft.mined:somemod.ore", lookUp));
        assertEquals(Component.translatable(StatColumn.NAME_AND_TYPE_KEY, Component.translatable("block.minecraft.diamond_ore"), Component.translatable("stat_type.minecraft.mined")),
                SettingValueTexts.ofStat("minecraft.mined:minecraft.diamond_ore", lookUp));
    }

    /**
     * Bug: a column button that says "None" or shows the key for a stat of the server, whose mod the client lacks
     */
    @Test
    void t711_apiStatNamedWithItsFallbacks() {
        StatColumn balance = new StatColumn("examplemod:balance", new StatText("stat.examplemod.balance", "Balance"), new StatText("stat_type.examplemod.money", "Money"), null,
                ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
        // The catalog of the last server: this one lacks the stat
        Function<String, Optional<StatColumn>> serverWithIt = knowing(balance);
        Function<String, Optional<StatColumn>> serverWithoutIt = knowing();

        assertEquals(Component.translatable(StatColumn.NAME_AND_TYPE_KEY, Component.translatableWithFallback("stat.examplemod.balance", "Balance"),
                Component.translatableWithFallback("stat_type.examplemod.money", "Money")), SettingValueTexts.ofStat("examplemod:balance", serverWithIt), "on a server with the stat");
        assertEquals(Component.literal("examplemod:balance"), SettingValueTexts.ofStat("examplemod:balance", serverWithoutIt), "on a server without it");
    }

    /**
     * Bug: a column marked that the server shows; every column with a mod's stat marked in the main menu or on a server without Scoreline; an empty column marked
     */
    @Test
    void t737_leftOutOnlyWhenTheServersStatsAreKnownAndLackIt() {
        StatColumn balance = new StatColumn("examplemod:balance", new StatText("stat.examplemod.balance", "Balance"), null, null, ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
        Function<String, Optional<StatColumn>> lookUp = knowing(balance);

        assertAll(() -> assertTrue(SettingValueTexts.isLeftOut("examplemod:gone", lookUp, true), "an unknown stat, with the server's stats"),
                () -> assertFalse(SettingValueTexts.isLeftOut("examplemod:balance", lookUp, true), "a known stat, with the server's stats"),
                () -> assertFalse(SettingValueTexts.isLeftOut("", lookUp, true), "an empty column, with the server's stats"),
                () -> assertFalse(SettingValueTexts.isLeftOut("examplemod:gone", lookUp, false), "an unknown stat, without the server's stats"));
    }

    /**
     * Makes a lookup that knows some columns only.
     *
     * @param columns the columns it finds by their stat IDs
     * @return the lookup; empty for any other ID
     */
    private static Function<String, Optional<StatColumn>> knowing(StatColumn... columns) {
        return statId -> Stream.of(columns).filter(column -> column.statId().equals(statId)).findFirst();
    }
}
