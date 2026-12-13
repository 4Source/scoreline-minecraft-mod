package io.github.foursource.scoreline.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;

import io.github.foursource.scoreline.client.ui.tabview.TabViewHook;
import net.minecraft.client.MouseHandler;

/**
 * Gives the mouse wheel to Scoreline's TAB list while it is shown, so it scrolls the list instead of changing the hotbar slot or the spectator's speed. The list is not a screen, so vanilla would
 * never send it the wheel.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    /** Never called: Mixin copies the mixin's members into {@code MouseHandler} and does not create the mixin class. */
    private MouseHandlerMixin() {}

    /**
     * Offers the wheel to the list and ends vanilla's method when the list took it. Runs at the check for a spectator: vanilla has added up the fractional steps of a trackpad by then, and uses the
     * wheel only after it. With a screen open, vanilla never gets here.
     *
     * @param handle the window the wheel turned in
     * @param xoffset the raw horizontal scroll
     * @param yoffset the raw vertical scroll
     * @param ci cancels vanilla's method
     * @param wheel vanilla's local variable with the whole steps; positive for up
     */
    @Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"), cancellable = true)
    private void scoreline$scrollTabList(long handle, double xoffset, double yoffset, CallbackInfo ci, @Local int wheel) {
        if (TabViewHook.onScroll(wheel)) {
            ci.cancel();
        }
    }
}
