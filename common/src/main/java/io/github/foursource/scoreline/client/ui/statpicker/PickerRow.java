package io.github.foursource.scoreline.client.ui.statpicker;

import java.util.List;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.net.wire.StatText;

/**
 * One row of the stat picker's list as the screen shows it: an item, block or mob whose stats open below it, or a stat.
 */
public sealed interface PickerRow {
    /** Which of a heading's stats follow it. */
    enum Opening {
        /** None. */
        CLOSED,
        /** Only those the search fits best. */
        BEST_MATCHES,
        /** All. */
        ALL
    }

    /**
     * An item, block or mob with several stats.
     *
     * @param objectId the part of its stats' IDs after the colon ({@code minecraft.diamond_ore}); with {@code name} it tells two headings apart
     * @param name its name
     * @param iconItemId the ID of the item drawn as its icon, or null when it has none
     * @param opening which of its stats follow this row
     * @param columnNumbers the other columns (from 1) that show one of its stats, in ascending order
     * @param mark the bar for the stats this heading hides, white before grey; none when it shows them all
     * @param modName the name of the mod the item, block or mob comes from, or empty for Minecraft's
     */
    record HeadingRow(String objectId, StatText name, @Nullable String iconItemId, Opening opening, List<Integer> columnNumbers, ColumnMark mark, String modName) implements PickerRow {
        /**
         * Tells whether another heading stands for the same item, block or mob, also when it is opened differently.
         *
         * @param other the other heading, for example of the rows before a toggle
         * @return whether both the ID and the name are equal
         */
        public boolean isSameObject(HeadingRow other) {
            return objectId.equals(other.objectId) && name.equals(other.name);
        }
    }

    /**
     * A stat, which a click picks.
     *
     * @param stat the stat
     * @param isUnderHeading whether the row belongs to the heading above it, so its type alone names it
     * @param columnNumber the other column (from 1) that shows the stat, or 0
     * @param isSelected whether the edited column shows the stat
     * @param shouldShowIcon whether the row draws its stat's icon: the stat has one, and no heading above it shows the same one
     * @param modName the name of the mod to show at the row's right end, or empty for none
     */
    record StatRow(StatColumn stat, boolean isUnderHeading, int columnNumber, boolean isSelected, boolean shouldShowIcon, String modName) implements PickerRow {
        /**
         * The sprite that stands for the stat's type: the one vanilla's statistics screen heads the type's column with.
         *
         * @return the sprite's ID; null for a stat that stands alone, whose icon is its item, and for a type without a sprite, as those of the mobs
         */
        public @Nullable String typeSpriteId() {
            if (!isUnderHeading) {
                return null;
            }
            return switch (stat.type().key()) {
            case "stat_type.minecraft.mined" -> "minecraft:statistics/block_mined";
            case "stat_type.minecraft.broken" -> "minecraft:statistics/item_broken";
            case "stat_type.minecraft.crafted" -> "minecraft:statistics/item_crafted";
            case "stat_type.minecraft.used" -> "minecraft:statistics/item_used";
            case "stat_type.minecraft.picked_up" -> "minecraft:statistics/item_picked_up";
            case "stat_type.minecraft.dropped" -> "minecraft:statistics/item_dropped";
            default -> null;
            };
        }

        /**
         * The bar of this row.
         *
         * @return white for the edited column's stat, grey for another column's, otherwise none
         */
        public ColumnMark mark() {
            if (isSelected) {
                return ColumnMark.EDITED;
            }
            else if (columnNumber != 0) {
                return ColumnMark.OTHER;
            }
            else {
                return ColumnMark.NONE;
            }
        }
    }
}
