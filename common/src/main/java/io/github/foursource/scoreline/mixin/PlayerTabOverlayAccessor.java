package io.github.foursource.scoreline.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;

/**
 * Reads the server's header and footer, which vanilla's list keeps in private fields without getters. The field names are given, because Mixin derives them only from {@code get…} names.
 */
@Mixin(PlayerTabOverlay.class)
public interface PlayerTabOverlayAccessor {
    /**
     * The server's header.
     *
     * @return the text the server shows above the list, or null when it sent none
     */
    @Accessor("header")
    @Nullable
    Component header();

    /**
     * The server's footer.
     *
     * @return the text the server shows below the list, or null when it sent none
     */
    @Accessor("footer")
    @Nullable
    Component footer();
}
