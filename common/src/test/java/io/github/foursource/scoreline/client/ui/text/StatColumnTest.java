package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.net.wire.ValueFormat;

public class StatColumnTest {
    /** A general stat: a name only. */
    private static final StatColumn JUMPS = new StatColumn("minecraft.custom:minecraft.jump", "stat.minecraft.jump", null, null, ValueFormat.of(Form.NUMBER));
    /** An object stat whose object has an item. */
    private static final StatColumn DIAMOND_ORE_MINED = new StatColumn("minecraft.mined:minecraft.diamond_ore", "block.minecraft.diamond_ore", "stat_type.minecraft.mined", "minecraft:diamond_ore",
            ValueFormat.of(Form.NUMBER));
    /** An object stat whose object has no item: a mob. */
    private static final StatColumn ZOMBIES_KILLED = new StatColumn("minecraft.killed:minecraft.zombie", "entity.minecraft.zombie", "scoreline.stat_type.killed", null, ValueFormat.of(Form.NUMBER));

    /**
     * The header as a string that names the function that made it and the keys it got, so a test sees which of the two was called.
     *
     * @param column the column
     * @param style the header style
     * @return {@code "translate(<key>)"} or {@code "nameAndType(<name key>, <type key>)"}
     */
    private static String header(StatColumn column, ColumnHeaderStyle style) {
        return column.header(style, key -> "translate(" + key + ")", (nameKey, typeKey) -> "nameAndType(" + nameKey + ", " + typeKey + ")");
    }

    /**
     * Bug: the header style applied to general stats
     */
    @ParameterizedTest
    @EnumSource(ColumnHeaderStyle.class)
    void t495_generalStatNamedByItsNameInEveryStyle(ColumnHeaderStyle style) {
        assertAll(() -> assertEquals("translate(stat.minecraft.jump)", header(JUMPS, style), "header"), () -> assertFalse(JUMPS.hasIcon(), "hasIcon"),
                () -> assertFalse(JUMPS.shouldShowIcon(style), "shouldShowIcon"));
    }

    /**
     * Bug: a style mapped to the wrong text or icon
     */
    @Test
    void t496_objectStatWithIconFollowsTheStyle() {
        String nameAndType = "nameAndType(block.minecraft.diamond_ore, stat_type.minecraft.mined)";
        assertAll(() -> assertTrue(DIAMOND_ORE_MINED.hasIcon(), "hasIcon"),
                () -> assertEquals(nameAndType, header(DIAMOND_ORE_MINED, ColumnHeaderStyle.ICON_NAME_AND_TYPE), "ICON_NAME_AND_TYPE: header"),
                () -> assertTrue(DIAMOND_ORE_MINED.shouldShowIcon(ColumnHeaderStyle.ICON_NAME_AND_TYPE), "ICON_NAME_AND_TYPE: shouldShowIcon"),
                () -> assertEquals(nameAndType, header(DIAMOND_ORE_MINED, ColumnHeaderStyle.NAME_AND_TYPE), "NAME_AND_TYPE: header"),
                () -> assertFalse(DIAMOND_ORE_MINED.shouldShowIcon(ColumnHeaderStyle.NAME_AND_TYPE), "NAME_AND_TYPE: shouldShowIcon"),
                () -> assertEquals("translate(stat_type.minecraft.mined)", header(DIAMOND_ORE_MINED, ColumnHeaderStyle.ICON_AND_TYPE), "ICON_AND_TYPE: header"),
                () -> assertTrue(DIAMOND_ORE_MINED.shouldShowIcon(ColumnHeaderStyle.ICON_AND_TYPE), "ICON_AND_TYPE: shouldShowIcon"));
    }

    /**
     * Bug: two mob columns both reading "Killed"
     */
    @ParameterizedTest
    @EnumSource(ColumnHeaderStyle.class)
    void t497_objectStatWithoutIconAlwaysNamesTheObject(ColumnHeaderStyle style) {
        assertAll(() -> assertEquals("nameAndType(entity.minecraft.zombie, scoreline.stat_type.killed)", header(ZOMBIES_KILLED, style), "header"),
                () -> assertFalse(ZOMBIES_KILLED.hasIcon(), "hasIcon"), () -> assertFalse(ZOMBIES_KILLED.shouldShowIcon(style), "shouldShowIcon"));
    }
}
