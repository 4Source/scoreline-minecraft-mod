package io.github.foursource.scoreline.client.ui.text;

import java.util.function.BiFunction;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * How one stat is shown in every view: its name, the item that stands for it and how its values are written.
 * <p>
 * It holds translation keys with their fallbacks, not finished texts, so a header follows the game's language, and the stat of a mod the client lacks still has a name. Only {@link #about} needs the
 * game's registries.
 *
 * @param statId the stat's ID as the protocol carries it
 * @param name a general stat's name, or that of the block, item or mob an object stat counts
 * @param type an object stat's type ("Times Mined"), or that of a general stat of the API which has one; otherwise null
 * @param iconItemId the ID of the item drawn as the stat's icon ({@code minecraft:diamond_ore}), or null when it has none, as Minecraft's general stats and mobs
 * @param format how the stat's values are written
 * @param modId the ID of the mod the stat's type comes from, for a general stat the stat itself; {@code minecraft} for Minecraft's
 * @param objectModId the ID of the mod the item, block or mob comes from; for a general stat the same as {@code modId}
 */
public record StatColumn(String statId, StatText name, @Nullable StatText type, @Nullable String iconItemId, ValueFormat format, String modId, String objectModId) {
    /** Scoreline's translation key that joins a stat's name and type, its two arguments: "Diamond Ore: Times Mined", or "Balance: Money" for a general stat with a type. */
    public static final String NAME_AND_TYPE_KEY = "scoreline.column.name_and_type";

    /**
     * Makes the column of a stat about an item, block or mob, whoever counts it: it is named after the object, and an item or block is its own icon.
     *
     * @param statId the stat's ID
     * @param object the item, block or entity type
     * @param type what the stat measures
     * @param iconItemId the icon of a stat about a mob, or null; ignored for an item or block
     * @param format how the stat's values are written
     * @param modId the ID of the mod the type comes from
     * @return the column; without an icon for a block that has no item, such as fire
     */
    public static StatColumn about(String statId, Object object, StatText type, @Nullable String iconItemId, ValueFormat format, String modId) {
        return switch (object) {
        case Block block -> new StatColumn(statId, new StatText(block.getDescriptionId(), null), type, iconOf(block.asItem()), format, modId, BuiltInRegistries.BLOCK.getKey(block).getNamespace());
        case Item item -> new StatColumn(statId, new StatText(item.getDescriptionId(), null), type, iconOf(item), format, modId, BuiltInRegistries.ITEM.getKey(item).getNamespace());
        case EntityType<?> entityType ->
            new StatColumn(statId, new StatText(entityType.getDescriptionId(), null), type, iconItemId, format, modId, BuiltInRegistries.ENTITY_TYPE.getKey(entityType).getNamespace());
        default -> throw new IllegalArgumentException("Not an item, block or entity type: " + object);
        };
    }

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
     * A stat without a type shows its name in every style. One with a type but without an icon always shows both: two mobs would otherwise both read "Killed".
     *
     * @param <T> the view's type of text
     * @param style the player's choice of what a header shows
     * @param translate makes the text of a name or a type
     * @param nameAndType makes the text that joins the name and the type, given in this order; see {@link #NAME_AND_TYPE_KEY}
     * @return the header's text, without the icon
     */
    public <T> T header(ColumnHeaderStyle style, Function<StatText, T> translate, BiFunction<StatText, StatText, T> nameAndType) {
        if (type == null) {
            return translate.apply(name);
        }
        else if (style == ColumnHeaderStyle.ICON_AND_TYPE && hasIcon()) {
            return translate.apply(type);
        }
        else {
            return nameAndType.apply(name, type);
        }
    }

    /**
     * Gives the ID of the item drawn as an icon.
     *
     * @param item the item, or air for none
     * @return its ID, or null for air
     */
    private static @Nullable String iconOf(Item item) {
        if (item == Items.AIR) {
            return null;
        }
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
