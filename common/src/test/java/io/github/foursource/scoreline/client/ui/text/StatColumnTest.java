package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;

public class StatColumnTest {
    /** A general stat: a name only. */
    private static final StatColumn JUMPS = new StatColumn("minecraft.custom:minecraft.jump", new StatText("stat.minecraft.jump", null), null, null, ValueFormat.of(Form.NUMBER), "minecraft",
            "minecraft");
    /** An object stat whose object has an item. */
    private static final StatColumn DIAMOND_ORE_MINED = new StatColumn("minecraft.mined:minecraft.diamond_ore", new StatText("block.minecraft.diamond_ore", null),
            new StatText("stat_type.minecraft.mined", null), "minecraft:diamond_ore", ValueFormat.of(Form.NUMBER), "minecraft", "minecraft");
    /** An object stat whose object has no item: a mob. */
    private static final StatColumn ZOMBIES_KILLED = new StatColumn("minecraft.killed:minecraft.zombie", new StatText("entity.minecraft.zombie", null),
            new StatText("scoreline.stat_type.killed", null), null, ValueFormat.of(Form.NUMBER), "minecraft", "minecraft");

    /** The texts of a mod's stats, with the fallbacks a client without the mod shows. */
    private static final StatText BALANCE = new StatText("stat.examplemod.balance", "Balance");
    private static final StatText MONEY = new StatText("stat_type.examplemod.money", "Money");
    private static final StatText QUESTS = new StatText("stat.examplemod.quests_completed", "Quests Completed");
    private static final StatText SMELTED = new StatText("stat_type.examplemod.smelted", "Times Smelted");
    private static final StatText DIAMOND_ORE = new StatText("block.minecraft.diamond_ore", null);
    private static final StatText ZOMBIE = new StatText("entity.minecraft.zombie", null);

    /** A mod's general stat without a type. */
    private static final StatColumn QUESTS_COMPLETED = new StatColumn("examplemod:quests_completed", QUESTS, null, null, ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
    /** A mod's general stat with a type and an icon. */
    private static final StatColumn BALANCE_WITH_ICON = new StatColumn("examplemod:balance", BALANCE, MONEY, "minecraft:gold_ingot", ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
    /** A mod's general stat with a type but no icon. */
    private static final StatColumn BALANCE_WITHOUT_ICON = new StatColumn("examplemod:balance", BALANCE, MONEY, null, ValueFormat.of(Form.NUMBER), "examplemod", "examplemod");
    /** A mod's stat about a block, with its item as the icon. */
    private static final StatColumn DIAMOND_ORE_SMELTED = new StatColumn("examplemod.smelted:minecraft.diamond_ore", DIAMOND_ORE, SMELTED, "minecraft:diamond_ore", ValueFormat.of(Form.NUMBER),
            "examplemod", "minecraft");
    /** A mod's stat about a mob, without an icon. */
    private static final StatColumn ZOMBIES_SMELTED = new StatColumn("examplemod.smelted:minecraft.zombie", ZOMBIE, SMELTED, null, ValueFormat.of(Form.NUMBER), "examplemod", "minecraft");

    /**
     * What a header was made from: the function that made it and the texts it got, in order.
     *
     * @param function {@code "translate"} or {@code "nameAndType"}
     * @param texts the texts the function got
     */
    private record Header(String function, List<StatText> texts) {}

    /**
     * Makes the header of a column, so a test sees which of the two functions was called and with what.
     *
     * @param column the column
     * @param style the header style
     * @return the function and the texts it got
     */
    private static Header header(StatColumn column, ColumnHeaderStyle style) {
        return column.header(style, text -> new Header("translate", List.of(text)), (name, type) -> new Header("nameAndType", List.of(name, type)));
    }

    /**
     * Checks that a header was made by one function from exactly the column's own texts: not copies, whose fallback could be lost.
     *
     * @param function the function expected to make it
     * @param expected the texts expected, each the same object as the column's
     * @param actual the header
     * @param message what is checked
     */
    private static void assertHeader(String function, List<StatText> expected, Header actual, String message) {
        assertEquals(function, actual.function(), message + ": function");
        assertEquals(expected.size(), actual.texts().size(), message + ": number of texts");
        for (int i = 0; i < expected.size(); i++) {
            assertSame(expected.get(i), actual.texts().get(i), message + ": text " + i);
        }
    }

    /**
     * Bug: the header style applied to general stats
     */
    @ParameterizedTest
    @EnumSource(ColumnHeaderStyle.class)
    void t495_generalStatNamedByItsNameInEveryStyle(ColumnHeaderStyle style) {
        assertAll(() -> assertHeader("translate", List.of(JUMPS.name()), header(JUMPS, style), "header"), () -> assertFalse(JUMPS.hasIcon(), "hasIcon"),
                () -> assertFalse(JUMPS.shouldShowIcon(style), "shouldShowIcon"));
    }

    /**
     * Bug: a style mapped to the wrong text or icon
     */
    @Test
    void t496_objectStatWithIconFollowsTheStyle() {
        List<StatText> nameAndType = List.of(DIAMOND_ORE_MINED.name(), DIAMOND_ORE_MINED.type());
        assertAll(() -> assertTrue(DIAMOND_ORE_MINED.hasIcon(), "hasIcon"),
                () -> assertHeader("nameAndType", nameAndType, header(DIAMOND_ORE_MINED, ColumnHeaderStyle.ICON_NAME_AND_TYPE), "ICON_NAME_AND_TYPE"),
                () -> assertTrue(DIAMOND_ORE_MINED.shouldShowIcon(ColumnHeaderStyle.ICON_NAME_AND_TYPE), "ICON_NAME_AND_TYPE: shouldShowIcon"),
                () -> assertHeader("nameAndType", nameAndType, header(DIAMOND_ORE_MINED, ColumnHeaderStyle.NAME_AND_TYPE), "NAME_AND_TYPE"),
                () -> assertFalse(DIAMOND_ORE_MINED.shouldShowIcon(ColumnHeaderStyle.NAME_AND_TYPE), "NAME_AND_TYPE: shouldShowIcon"),
                () -> assertHeader("translate", List.of(DIAMOND_ORE_MINED.type()), header(DIAMOND_ORE_MINED, ColumnHeaderStyle.ICON_AND_TYPE), "ICON_AND_TYPE"),
                () -> assertTrue(DIAMOND_ORE_MINED.shouldShowIcon(ColumnHeaderStyle.ICON_AND_TYPE), "ICON_AND_TYPE: shouldShowIcon"));
    }

    /**
     * Bug: two mob columns both reading "Killed"
     */
    @ParameterizedTest
    @EnumSource(ColumnHeaderStyle.class)
    void t497_objectStatWithoutIconAlwaysNamesTheObject(ColumnHeaderStyle style) {
        assertAll(() -> assertHeader("nameAndType", List.of(ZOMBIES_KILLED.name(), ZOMBIES_KILLED.type()), header(ZOMBIES_KILLED, style), "header"),
                () -> assertFalse(ZOMBIES_KILLED.hasIcon(), "hasIcon"), () -> assertFalse(ZOMBIES_KILLED.shouldShowIcon(style), "shouldShowIcon"));
    }

    /**
     * Bug: the key shown in place of the name, because a header passed on a text without its fallback
     */
    @ParameterizedTest
    @EnumSource(ColumnHeaderStyle.class)
    void t710_textsWithFallbacksPassedOnUnchanged(ColumnHeaderStyle style) {
        boolean isTypeAlone = style == ColumnHeaderStyle.ICON_AND_TYPE;
        assertAll(() -> assertHeader("translate", List.of(QUESTS), header(QUESTS_COMPLETED, style), "general stat without a type"),
                () -> assertHeader("nameAndType", List.of(ZOMBIE, SMELTED), header(ZOMBIES_SMELTED, style), "mob without an icon"),
                () -> assertHeader(isTypeAlone ? "translate" : "nameAndType", isTypeAlone ? List.of(SMELTED) : List.of(DIAMOND_ORE, SMELTED), header(DIAMOND_ORE_SMELTED, style), "block with an icon"),
                // A general stat with a type is chosen like an object stat: the type alone needs the icon beside it
                () -> assertHeader(isTypeAlone ? "translate" : "nameAndType", isTypeAlone ? List.of(MONEY) : List.of(BALANCE, MONEY), header(BALANCE_WITH_ICON, style),
                        "general stat with a type and an icon"),
                () -> assertHeader("nameAndType", List.of(BALANCE, MONEY), header(BALANCE_WITHOUT_ICON, style), "general stat with a type, without an icon"));
    }

    /**
     * Bug: a column about something that is no item, block or mob, named after nothing, instead of the caller learning its mistake
     */
    @Test
    void t710_aboutRefusesWhatIsNoItemBlockOrMob() {
        assertThrows(IllegalArgumentException.class, () -> StatColumn.about("examplemod.smelted:minecraft.swiftness", "not an object", SMELTED, null, ValueFormat.of(Form.NUMBER), "examplemod"));
    }
}
