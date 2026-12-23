package io.github.foursource.scoreline.mixin;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import io.github.foursource.scoreline.client.ui.tabview.TabView;
import io.github.foursource.scoreline.client.ui.tabview.TabViewHook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

/**
 * Replaces vanilla's TAB list with Scoreline's. Wraps the one call in {@code Hud.extractTabList} that draws vanilla's list, so vanilla still decides when the list shows, with one exception: a player
 * alone in their own world also sees it when it has stat columns. A wrap, unlike a redirect, lets other mods wrap the same call too.
 */
@Mixin(Hud.class)
public abstract class HudMixin {
    /** Never called: Mixin copies the mixin's members into {@code Hud} and does not create the mixin class. */
    private HudMixin() {}

    /** Draws the installed {@link TabView} instead of vanilla's list, or vanilla's list when none is installed, so a missing install never hides it. */
    @WrapOperation(method = "extractTabList", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V"))
    private void scoreline$wrapTabList(PlayerTabOverlay overlay, GuiGraphicsExtractor graphics, int screenWidth, Scoreboard scoreboard, @Nullable Objective displayObjective,
            Operation<Void> original) {
        Optional<TabView> view = TabViewHook.installed();
        if (view.isPresent()) {
            view.get().draw(overlay, graphics, screenWidth, scoreboard, displayObjective);
        }
        else {
            original.call(overlay, graphics, screenWidth, scoreboard, displayObjective);
        }
    }

    /**
     * Lets the list show to a player who is alone in their own world, if it has stat columns. Vanilla hides it only when the game runs its own server, so for this one decision the game counts as not
     * running one.
     *
     * @param isLocalServer whether the game runs its own server, or what another mod made of it
     * @return {@code false} if there are stat columns to show, otherwise the given value
     */
    @ModifyExpressionValue(method = "extractTabList", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isLocalServer()Z"))
    private boolean scoreline$showListWhenAlone(boolean isLocalServer) {
        return isLocalServer && !TabViewHook.hasStatColumns();
    }
}
