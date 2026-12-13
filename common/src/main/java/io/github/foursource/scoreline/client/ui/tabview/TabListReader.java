package io.github.foursource.scoreline.client.ui.tabview;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.mixin.PlayerTabOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

/**
 * Reads what one frame of the TAB list needs from the running game: the listed players with their display names, ping and objective score, the server's header and footer wrapped to the list's width,
 * and the player's background setting. It measures every text with the game's font, so the code that decides the frame works with widths only.
 * <p>
 * The texts themselves are made by {@link GameTexts}, which it gives the game's font.
 * <p>
 * Reading code: it needs a running client, so it has no unit tests and makes no decisions of its own. Used on the render thread only. Between frames it keeps only the font measurements of the
 * layout's smallest widths and what its {@link GameTexts} keep, until {@link #forget} is called.
 */
public class TabListReader {
    // Texts whose widths in the game's font are the layout's smallest widths (LayoutMetrics): measured rather than fixed in pixels, so they follow the font
    /** A name is never narrower than eight characters. */
    private static final String SAMPLE_TEXT_MIN_NAME = "abcdefgh";
    /** A stat column's width before it narrows: eight characters. */
    private static final String SAMPLE_TEXT_MIN_STAT = "abcdefgh";
    /** A narrowed stat column: four characters. */
    private static final String SAMPLE_TEXT_NARROW_STAT = "abcd";
    /** A single space, whose width vanilla puts before a number objective. */
    private static final String SAMPLE_TEXT_SPACE = " ";

    private final Minecraft minecraft;
    /** The layout's smallest widths, measured with the game's font. */
    private LayoutMetrics metrics;
    /** The width of a space, which vanilla puts before a number objective. */
    private int spaceWidth;
    /** True until {@link #metrics} and {@link #spaceWidth} are measured, and again after each resource reload, which can change the font. */
    private boolean isMetricsStale = true;

    /** Makes and measures the game's texts; kept, as it keeps the translated ones. */
    private final GameTexts texts;

    /**
     * Creates the reader; nothing is measured until the first frame.
     *
     * @param minecraft the running client, for its font, options, connection and HUD ticks
     */
    public TabListReader(Minecraft minecraft) {
        this.minecraft = minecraft;
        // The font is asked for on each call: the client is still starting when the reader is created
        this.texts = new GameTexts(text -> minecraft.font.width(text));
    }

    /**
     * Reads one frame's input. Measures the layout's smallest widths first if they are not measured yet or were forgotten.
     *
     * @param overlay vanilla's list, for the players' display names and the server's header and footer
     * @param screenWidth the GUI's width in scaled pixels
     * @param screenHeight the GUI's height in scaled pixels
     * @param scoreboard the level's scoreboard, for the objective's scores
     * @param displayObjective the objective shown in the list, or null when there is none
     * @return the frame's input, with the listed players in the order the client's player list holds them, {@link #texts()} as its texts, and the current time and HUD tick
     */
    public FrameInput<FormattedCharSequence> read(PlayerTabOverlay overlay, int screenWidth, int screenHeight, Scoreboard scoreboard, @Nullable Objective displayObjective) {
        long tick = minecraft.gui.hud.getGuiTicks();
        long nowMillis = Util.getMillis();
        Font font = minecraft.font;
        if (isMetricsStale) {
            buildMetrics(font);
        }
        NumberFormat objectiveFormat = displayObjective != null ? displayObjective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT) : StyledFormat.PLAYER_LIST_DEFAULT;
        ObjectiveKind objectiveKind = switch (displayObjective == null ? null : displayObjective.getRenderType()) {
        case HEARTS -> ObjectiveKind.HEARTS;
        case INTEGER -> ObjectiveKind.INTEGER;
        case null -> ObjectiveKind.NONE;
        };
        Collection<PlayerInfo> online = minecraft.getConnection().getListedOnlinePlayers();
        List<PlayerEntry<FormattedCharSequence>> players = new ArrayList<>(online.size());
        for (PlayerInfo playerInfo : online) {
            Component name = overlay.getNameForDisplay(playerInfo);

            int health = 0;
            MeasuredText<FormattedCharSequence> number = null;

            if (displayObjective != null) {
                ReadOnlyScoreInfo scoreInfo = scoreboard.getPlayerScoreInfo(ScoreHolder.fromGameProfile(playerInfo.getProfile()), displayObjective);

                // Spectators get no objective, as in vanilla's list
                if (objectiveKind == ObjectiveKind.HEARTS && playerInfo.getGameMode() != GameType.SPECTATOR) {
                    // A player without a score has 0 health, as in vanilla
                    health = scoreInfo != null ? scoreInfo.value() : 0;
                }
                else if (objectiveKind == ObjectiveKind.INTEGER && playerInfo.getGameMode() != GameType.SPECTATOR) {
                    // A player without a score shows nothing, as in vanilla
                    if (scoreInfo != null) {
                        number = texts.measure(scoreInfo.formatValue(objectiveFormat));
                    }
                }
            }

            players.add(new PlayerEntry<>(playerInfo.getProfile().id(), playerInfo.getTabListOrder(), playerInfo.getGameMode() == GameType.SPECTATOR,
                    playerInfo.getTeam() == null ? "" : playerInfo.getTeam().getName(), playerInfo.getProfile().name(), texts.measure(name), playerInfo.getLatency(), health, number));
        }

        // The server's header and footer, wrapped to the list's available width as in vanilla
        PlayerTabOverlayAccessor acc = (PlayerTabOverlayAccessor) overlay;
        List<MeasuredText<FormattedCharSequence>> headerLines = wrap(acc.header(), font, TabListLayout.availableWidth(screenWidth));
        List<MeasuredText<FormattedCharSequence>> footerLines = wrap(acc.footer(), font, TabListLayout.availableWidth(screenWidth));

        @Nullable
        MeasuredText<FormattedCharSequence> objectiveHeader = null;
        if (displayObjective != null) {
            Component objectiveHeaderText = ObjectiveHeader.textOf(displayObjective);
            if (objectiveHeaderText != null) {
                objectiveHeader = texts.measure(objectiveHeaderText);
            }
        }

        return new FrameInput<>(screenWidth, screenHeight, headerLines, footerLines, minecraft.getConnection().onlineMode(), objectiveKind, objectiveHeader, players, texts, metrics, spaceWidth,
                nowMillis, tick);
    }

    /**
     * The game's texts, for drawing the frame that was read.
     *
     * @return the same texts on every call, measured with the game's font
     */
    public GameTexts texts() {
        return texts;
    }

    /**
     * The frame's colors. The rows' background follows the player's text background opacity setting, as in vanilla's list.
     *
     * @return the colors for this frame
     */
    public TabListColors colors() {
        return new TabListColors(minecraft.options.getBackgroundColor(TabListColors.DEFAULT_ROW_BACKGROUND));
    }

    /**
     * Forgets the measured smallest widths and the kept translated texts, because a resource reload can change the font and the language; the next frame makes and measures them again.
     */
    public void forget() {
        isMetricsStale = true;
        texts.forget();
    }

    /**
     * Forgets the texts if the font's widths changed, which an option such as Force Unicode Font does without reloading the resources. Call it before each frame.
     *
     * @return {@code true} if the font changed since the last frame, so kept texts have the wrong width
     */
    public boolean checkFontChanged() {
        if (isMetricsStale || minecraft.font.width(SAMPLE_TEXT_MIN_NAME) == metrics.minNameWidth()) {
            return false;
        }
        forget();
        return true;
    }

    /** Measures the layout's smallest widths and the width of a space with the game's font. */
    private void buildMetrics(Font font) {
        metrics = new LayoutMetrics(font.width(SAMPLE_TEXT_MIN_NAME), font.width(SAMPLE_TEXT_MIN_STAT), font.width(SAMPLE_TEXT_NARROW_STAT));
        spaceWidth = font.width(SAMPLE_TEXT_SPACE);
        isMetricsStale = false;
    }

    /**
     * Wraps one of the server's texts into measured lines, as vanilla wraps its header and footer.
     *
     * @param component the server's header or footer, or null when it sent none
     * @param width the widest a line may be
     * @return the lines in order, or no lines for a null text
     */
    private List<MeasuredText<FormattedCharSequence>> wrap(@Nullable Component component, Font font, int width) {
        if (component == null) {
            return List.of();
        }

        List<FormattedCharSequence> split = font.split(component, width);
        List<MeasuredText<FormattedCharSequence>> lines = new ArrayList<>(split.size());
        for (FormattedCharSequence line : split) {
            lines.add(texts.measure(line));
        }

        return lines;
    }
}
