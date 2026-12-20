package io.github.foursource.scoreline.client.ui.text;

import java.util.function.BiFunction;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.net.wire.ValueFormat;

/**
 * How one stat is shown in every view: its name, the item that stands for it and how its values are written.
 * <p>
 * Plain Java, so it can be tested without a running game. It holds translation keys, not texts, so a header follows the game's language.
 *
 * @param statId the stat's ID as the protocol carries it
 * @param nameKey the translation key of a general stat's name ({@code stat.minecraft.jump}) or of the block, item or mob an object stat counts ({@code block.minecraft.diamond_ore})
 * @param typeKey the translation key of an object stat's type ({@code stat_type.minecraft.mined}), or null for a general stat
 * @param iconItemId the ID of the item drawn as the stat's icon ({@code minecraft:diamond_ore}), or null when it has none, as general stats and mobs
 * @param format how the stat's values are written
 */
public record StatColumn(String statId, String nameKey, @Nullable String typeKey, @Nullable String iconItemId, ValueFormat format) {
    /** Scoreline's translation key that joins an object's name and the stat type, its two arguments: "Diamond Ore: Times Mined". */
    public static final String NAME_AND_TYPE_KEY = "scoreline.column.name_and_type";

    /**
     * Tells whether an item stands for this stat.
     *
     * @return true when {@link #iconItemId()} is not null
     */
    public boolean hasIcon() {
        return iconItemId != null;
    }

    /**
     * Tells whether the header shows the icon.
     *
     * @param style the player's choice of what a header shows
     * @return true when the stat has an icon and the style includes it
     */
    public boolean shouldShowIcon(ColumnHeaderStyle style) {
        if (!hasIcon()) {
            return false;
        }
        return switch (style) {
        case ColumnHeaderStyle.ICON_NAME_AND_TYPE -> true;
        case ColumnHeaderStyle.NAME_AND_TYPE -> false;
        case ColumnHeaderStyle.ICON_AND_TYPE -> true;
        };
    }

    /**
     * Decides the header's text. The view passes in how it makes its texts, so every view names a stat the same way.
     * <p>
     * A general stat shows its name in every style. An object stat without an icon always shows name and type: two mobs would otherwise both read "Killed".
     *
     * @param <T> the view's type of text
     * @param style the player's choice of what a header shows
     * @param translate makes the text of one translation key
     * @param nameAndType makes the text that joins the name and the type, given their keys in this order; see {@link #NAME_AND_TYPE_KEY}
     * @return the header's text, without the icon
     */
    public <T> T header(ColumnHeaderStyle style, Function<String, T> translate, BiFunction<String, String, T> nameAndType) {
        if (typeKey == null) {
            return translate.apply(nameKey);
        }
        else if (style == ColumnHeaderStyle.ICON_AND_TYPE && hasIcon()) {
            return translate.apply(typeKey);
        }
        else {
            return nameAndType.apply(nameKey, typeKey);
        }
    }
}
