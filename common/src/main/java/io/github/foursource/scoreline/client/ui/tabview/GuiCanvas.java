package io.github.foursource.scoreline.client.ui.tabview;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;

/**
 * The game's side of {@link TabListCanvas}: each call goes to vanilla's {@link GuiGraphicsExtractor}, with the game's font, its GUI atlas and the players' skins.
 * <p>
 * Drawing code: it needs a running client, so it has no unit tests and makes no decisions beyond what vanilla's list does for a head. Created for each frame, on the render thread only.
 */
public class GuiCanvas implements TabListCanvas<FormattedCharSequence> {
    private final GuiGraphicsExtractor graphics;
    private final Minecraft minecraft;
    /** The game's identifier of each sprite, made the first time the sprite is drawn and kept for every later frame and canvas. */
    private static final Map<ListSprite, Identifier> sprites = new EnumMap<>(ListSprite.class);

    /**
     * Creates the canvas for one frame.
     *
     * @param graphics where the frame's texts, fills and sprites go
     * @param minecraft the running client, for its font, connection and level
     */
    public GuiCanvas(GuiGraphicsExtractor graphics, Minecraft minecraft) {
        this.graphics = graphics;
        this.minecraft = minecraft;
    }

    @Override
    public void fill(int left, int top, int right, int bottom, int color) {
        graphics.fill(left, top, right, bottom, color);
    }

    @Override
    public void horizontalLine(int left, int right, int y, int color) {
        graphics.horizontalLine(left, right, y, color);
    }

    @Override
    public void text(FormattedCharSequence text, int x, int y, int color) {
        graphics.text(minecraft.font, text, x, y, color);
    }

    @Override
    public void drawSprite(ListSprite sprite, int x, int y, int width, int height) {
        Identifier identifier = sprites.computeIfAbsent(sprite, k -> Identifier.withDefaultNamespace(k.path()));
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, identifier, x, y, width, height);
    }

    @Override
    public void drawHead(UUID uuid, int x, int y) {
        ClientPacketListener connection = minecraft.getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(uuid);
        if (info == null) {
            // Left between reading and drawing, or no connection: no head, as the row still shows the name
            return;
        }
        Player entity = minecraft.level.getPlayerByUUID(uuid);
        boolean isFlipped = entity != null && AvatarRenderer.isPlayerUpsideDown(entity);
        PlayerFaceExtractor.extractRenderState(graphics, info.getSkin().body().texturePath(), x, y, 8, info.showHat(), isFlipped, -1);
    }

    @Override
    public void enableScissor(int left, int top, int right, int bottom) {
        graphics.enableScissor(left, top, right, bottom);
    }

    @Override
    public void disableScissor() {
        graphics.disableScissor();
    }

}
