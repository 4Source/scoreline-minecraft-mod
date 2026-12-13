package io.github.foursource.scoreline.client.ui.tabview;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.mixin.PlayerTabOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

/**
 * Reads what one frame of the TAB list needs from the running game: the listed players with their display names, ping and objective score, the server's header and footer wrapped to the list's width,
 * and the player's background setting. It measures every text with the game's font, so the code that decides the frame works with widths only.
 * <p>
 * Also the game's {@link TabListTexts}: it turns literal and translated texts into the game's texts, measured with its font.
 * <p>
 * Reading code: it needs a running client, so it has no unit tests and makes no decisions of its own. Used on the render thread only. Between frames it keeps only the font measurements of the
 * layout's smallest widths and the translated texts made without arguments or from keys alone, until {@link #forget} is called, and the item stacks of the header icons.
 */
public class TabListReader implements TabListTexts<FormattedCharSequence> {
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

    /**
     * The translated texts made without arguments, such as the stat headers, by their key: they change only with the language or the font, so each is made and measured once until {@link #forget}.
     * Texts with arguments and literal texts are not kept, as their content changes.
     */
    private final Map<String, MeasuredText<FormattedCharSequence>> translatableCache = new HashMap<>();
    /** The texts of {@link #translatableOfKeys}, by key, name key and type key: nested, so finding one builds no joined key. Kept until {@link #forget}. */
    private final Map<String, Map<String, Map<String, MeasuredText<FormattedCharSequence>>>> translatableOfKeysCache = new HashMap<>();
    /** The stack drawn for each header icon, by item ID, so no frame makes one anew. An item does not change with the resources, so {@link #forget} keeps them. */
    private final Map<String, ItemStack> itemStackCache = new HashMap<>();

    /**
     * Creates the reader; nothing is measured until the first frame.
     *
     * @param minecraft the running client, for its font, options, connection and HUD ticks
     */
    public TabListReader(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    /**
     * Reads one frame's input. Measures the layout's smallest widths first if they are not measured yet or were forgotten.
     *
     * @param overlay vanilla's list, for the players' display names and the server's header and footer
     * @param screenWidth the GUI's width in scaled pixels
     * @param screenHeight the GUI's height in scaled pixels
     * @param scoreboard the level's scoreboard, for the objective's scores
     * @param displayObjective the objective shown in the list, or null when there is none
     * @return the frame's input, with the listed players in the order the client's player list holds them, this reader as its texts, and the current time and HUD tick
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
            FormattedCharSequence text = name.getVisualOrderText();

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
                        FormattedCharSequence score = scoreInfo.formatValue(objectiveFormat).getVisualOrderText();
                        number = new MeasuredText<>(score, font.width(score));
                    }
                }
            }

            players.add(new PlayerEntry<>(playerInfo.getProfile().id(), playerInfo.getTabListOrder(), playerInfo.getGameMode() == GameType.SPECTATOR,
                    playerInfo.getTeam() == null ? "" : playerInfo.getTeam().getName(), playerInfo.getProfile().name(), new MeasuredText<>(text, font.width(text)), playerInfo.getLatency(), health,
                    number));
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
                FormattedCharSequence sequence = objectiveHeaderText.getVisualOrderText();
                objectiveHeader = new MeasuredText<>(sequence, font.width(sequence));
            }
        }

        return new FrameInput<>(screenWidth, screenHeight, headerLines, footerLines, minecraft.getConnection().onlineMode(), objectiveKind, objectiveHeader, players, this, metrics, spaceWidth,
                nowMillis, tick);
    }

    /**
     * Makes a literal text and measures it with the game's font. Made anew on each call, as literal texts such as stat values change.
     */
    @Override
    public MeasuredText<FormattedCharSequence> literal(String text) {
        FormattedCharSequence sequence = Component.literal(text).getVisualOrderText();
        return new MeasuredText<>(sequence, minecraft.font.width(sequence));
    }

    /**
     * Makes a text in the player's language and measures it with the game's font. One without arguments is kept by its key until {@link #forget}, so a stat header is made once per language; one with
     * arguments, such as the health, is made anew on each call.
     */
    @Override
    public MeasuredText<FormattedCharSequence> translatable(String key, Object... args) {
        if (args.length == 0) {
            return translatableCache.computeIfAbsent(key, k -> {
                FormattedCharSequence sequence = Component.translatable(key).getVisualOrderText();
                return new MeasuredText<>(sequence, minecraft.font.width(sequence));
            });
        }
        else {
            FormattedCharSequence sequence = Component.translatable(key, args).getVisualOrderText();
            return new MeasuredText<>(sequence, minecraft.font.width(sequence));
        }
    }

    /**
     * Makes a text from three translation keys and measures it with the game's font. Kept until {@link #forget}, so each stat header is made once per language.
     */
    @Override
    public MeasuredText<FormattedCharSequence> translatableOfKeys(String key, String nameKey, String typeKey) {
        return translatableOfKeysCache.computeIfAbsent(key, k -> new HashMap<>()).computeIfAbsent(nameKey, k -> new HashMap<>()).computeIfAbsent(typeKey, k -> {
            FormattedCharSequence sequence = Component.translatable(key, Component.translatable(nameKey), Component.translatable(typeKey)).getVisualOrderText();
            return new MeasuredText<>(sequence, minecraft.font.width(sequence));
        });
    }

    /**
     * The stack to draw for an item, made the first time the item is asked for and kept.
     *
     * @param itemId the item's ID, for example {@code minecraft:diamond_ore}
     * @return the item's stack, the same one on every call
     */
    public ItemStack itemStack(String itemId) {
        return itemStackCache.computeIfAbsent(itemId, id -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id))));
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
        translatableCache.clear();
        translatableOfKeysCache.clear();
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
            lines.add(new MeasuredText<>(line, font.width(line)));
        }

        return lines;
    }
}
