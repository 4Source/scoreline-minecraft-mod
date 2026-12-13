package io.github.foursource.scoreline.client.ui.tabview;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

/**
 * Scoreline's TAB list, drawn in place of vanilla's: one list of players with their objective, the stat columns and ping, below the server's header and above its footer.
 * <p>
 * Only connects the parts: each frame {@link TabListReader} reads the game, {@link TabListState} decides the frame, and {@link TabListPainter} paints it on a {@link GuiCanvas}. It calculates nothing
 * itself. It needs a running client, so it has no unit tests.
 * <p>
 * Used on the render thread only. What is kept between frames is kept by the state (the hearts, the first player shown) and by the reader (the font measurements).
 */
public class TabView {
    private final Minecraft minecraft;
    private final TabListState state;
    private final TabListReader reader;

    /**
     * Creates the view; the loader installs it with {@link TabViewHook#install}.
     *
     * @param minecraft the running client, for the reader and each frame's canvas
     * @param state decides each frame and keeps what carries over to the next one
     */
    public TabView(Minecraft minecraft, TabListState state) {
        this.minecraft = minecraft;
        this.state = state;
        this.reader = new TabListReader(minecraft);
    }

    /**
     * Draws one frame of the list. Called in place of vanilla's {@code PlayerTabOverlay.extractRenderState}, with its arguments, while TAB is held.
     *
     * @param overlay vanilla's list, for the players' display names and the server's header and footer
     * @param graphics where the frame's texts, fills and sprites go
     * @param screenWidth the GUI's width in scaled pixels
     * @param scoreboard the level's scoreboard, for the objective's scores
     * @param displayObjective the objective shown in the list, or null when there is none
     */
    public void draw(PlayerTabOverlay overlay, GuiGraphicsExtractor graphics, int screenWidth, Scoreboard scoreboard, @Nullable Objective displayObjective) {
        if (reader.checkFontChanged()) {
            state.forgetTexts();
        }
        TabListPainter.paint(state.decideFrame(reader.read(overlay, screenWidth, graphics.guiHeight(), scoreboard, displayObjective)), reader.colors(), reader,
                new GuiCanvas(graphics, minecraft, reader::itemStack));
    }

    /**
     * Forgets the text measurements, because a resource reload can change the font and the language; the next frame measures again. Called by the loader's reload listener, after the fonts are
     * reloaded.
     */
    public void onResourcesReloaded() {
        reader.forget();
        state.forgetTexts();
    }

    /**
     * Hands the mouse wheel to the list. Called through {@link TabViewHook#onScroll} when the wheel turns while no screen is open.
     *
     * @param wheel the wheel's steps; positive for up
     * @return {@code true} if the list is shown and took the wheel, so the game must not use it too
     */
    public boolean onScroll(int wheel) {
        return state.onScroll(wheel);
    }
}
