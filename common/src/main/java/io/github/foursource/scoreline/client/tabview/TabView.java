package io.github.foursource.scoreline.client.tabview;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.ClientStats;
import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.StatColumn;
import io.github.foursource.scoreline.mixin.PlayerTabOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * Scoreline's TAB list, drawn in place of vanilla's: one list of players with their objective, the stat columns and ping, below the server's header and above its footer.
 * <p>
 * Each frame it reads the game's state, measures the texts with the game's font and hands the widths to {@link TabListLayout}, which decides widths, rows and "+N more"; {@link TextScroll} and
 * {@link HealthBlink} decide what moves. This class only carries out those decisions. It is drawing code and needs a running client, so it has no unit tests.
 * <p>
 * Used on the render thread only. Between frames it keeps the hearts of the current showing, the first player shown, and the text measurements, which change only with a resource reload.
 */
public class TabView {
    /** What a cell without a value shows. One constant, so a missing value costs no new string. */
    private static final String MISSING = "–";
    // Vanilla's ping icons, the same its list uses: unknown, then from the best connection (5 bars) to the worst (1 bar)
    private static final Identifier PING_UNKNOWN_SPRITE = Identifier.withDefaultNamespace("icon/ping_unknown");
    private static final Identifier PING_5_SPRITE = Identifier.withDefaultNamespace("icon/ping_5");
    private static final Identifier PING_4_SPRITE = Identifier.withDefaultNamespace("icon/ping_4");
    private static final Identifier PING_3_SPRITE = Identifier.withDefaultNamespace("icon/ping_3");
    private static final Identifier PING_2_SPRITE = Identifier.withDefaultNamespace("icon/ping_2");
    private static final Identifier PING_1_SPRITE = Identifier.withDefaultNamespace("icon/ping_1");
    /** The width vanilla's list gives a health objective: 10 hearts of 9 pixels. */
    public static final int HEARTS_WIDTH = 90;
    // Vanilla's heart sprites for a health objective, the same its list uses
    private static final Identifier HEART_CONTAINER_SPRITE = Identifier.withDefaultNamespace("hud/heart/container");
    private static final Identifier HEART_FULL_SPRITE = Identifier.withDefaultNamespace("hud/heart/full");
    private static final Identifier HEART_HALF_SPRITE = Identifier.withDefaultNamespace("hud/heart/half");
    private static final Identifier HEART_CONTAINER_BLINKING_SPRITE = Identifier.withDefaultNamespace("hud/heart/container_blinking");
    private static final Identifier HEART_FULL_BLINKING_SPRITE = Identifier.withDefaultNamespace("hud/heart/full_blinking");
    private static final Identifier HEART_ABSORBING_FULL_BLINKING_SPRITE = Identifier.withDefaultNamespace("hud/heart/absorbing_full_blinking");
    private static final Identifier HEART_HALF_BLINKING_SPRITE = Identifier.withDefaultNamespace("hud/heart/half_blinking");
    private static final Identifier HEART_ABSORBING_HALF_BLINKING_SPRITE = Identifier.withDefaultNamespace("hud/heart/absorbing_half_blinking");
    // Texts whose widths in the game's font are the layout's smallest widths (LayoutMetrics): measured rather than fixed in pixels, so they follow the font
    /** A name is never narrower than eight characters. */
    private static final String SAMPLE_TEXT_MIN_NAME = "abcdefgh";
    /** A stat column's width before it narrows: eight characters. */
    private static final String SAMPLE_TEXT_MIN_STAT = "abcdefgh";
    /** A narrowed stat column: four characters. */
    private static final String SAMPLE_TEXT_NARROW_STAT = "abcd";
    /** Behind the whole list and the server's header and footer: half-transparent black, as vanilla's list. */
    private static final int LIST_BACKGROUND_COLOR = 0x80000000;
    /** Each row's background before the player's text-background setting, as vanilla passes to getBackgroundColor. */
    private static final int ROW_BACKGROUND_COLOR = 0x20FFFFFF;
    /** Names, values and the server's header and footer. */
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    /** Spectators' names, as vanilla's list draws them. */
    private static final int SPECTATOR_TEXT_COLOR = 0x90FFFFFF;
    /** Stat column headers. */
    private static final int HEADER_TEXT_COLOR = 0xFFAAAAAA;
    /** The line under the header row. */
    private static final int HEADER_LINE_COLOR = 0xFFAAAAAA;
    /** The pixel vanilla's list leaves between the widest name and the objective; counted in the objective's width. */
    private static final int OBJECTIVE_GAP = 1;
    private final Minecraft minecraft;
    private final ScorelineClient client;
    private final TabListOrder order;
    /** The hearts of every player listed with a health objective, kept while the list stays open, so a drop can blink. */
    private final Map<UUID, HealthBlink> blinks;
    /** Each stat column's header text and its width, by stat ID. Measured on first use, so a column that arrives with a later hello is measured then. */
    private final Map<String, ComponentEntry> statHeader;
    /** The layout's smallest widths, measured with the game's font. */
    private LayoutMetrics metrics;
    /** The width of a space, which vanilla puts before a number objective. */
    private int spaceWidth;
    /** True until {@link #metrics} and {@link #spaceWidth} are measured, and again after each resource reload, which can change the font. */
    private boolean isMetricsStale = true;
    /** The first player shown, as the last frame's layout clamped it; scrolling (v0.5) will change it. */
    private int firstPlayer;

    /**
     * Creates the view; the loader installs it with {@link TabViewHook#install}.
     *
     * @param minecraft the running client, for its font, options, player list and level
     * @param client the client side of Scoreline, for the stat columns and values, and to report each drawn frame
     * @param order the order of the listed players
     */
    public TabView(Minecraft minecraft, ScorelineClient client, TabListOrder order) {
        this.minecraft = minecraft;
        this.client = client;
        this.order = order;
        this.blinks = new HashMap<>();
        this.statHeader = new HashMap<>();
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
        long tick = minecraft.gui.hud.getGuiTicks();
        long nowMillis = Util.getMillis();
        Font font = minecraft.font;
        if (isMetricsStale) {
            buildMetrics(font);
        }
        ObjectiveKind objectiveKind = ObjectiveKind.getKind(displayObjective);
        NumberFormat objectiveFormat = displayObjective != null ? displayObjective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT) : StyledFormat.PLAYER_LIST_DEFAULT;
        ClientStats clientStats = client.getStats();
        List<StatColumn> statColumns = client.statColumns();
        List<Integer> statHeaderWidths = new ArrayList<>(statColumns.size());
        final int rowBackgroundColor = minecraft.options.getBackgroundColor(ROW_BACKGROUND_COLOR);
        reportFrame();

        for (StatColumn statColumn : statColumns) {
            statHeaderWidths.add(statHeader.computeIfAbsent(statColumn.statId(), k -> {
                MutableComponent statHeaderText = Component.translatable(statColumn.translationKey());
                return new ComponentEntry(statHeaderText, font.width(statHeaderText));
            }).width());
        }

        // Every listed player is measured, not only the shown ones: the layout's widths and the scroll count all rows, so they do not jump while scrolling
        int widestName = 0;
        int widestObjective = 0;
        List<PlayerInfo> players = players();
        // The players with hearts this frame; the HealthBlinks of all others are dropped after the loop
        Set<UUID> listed = new HashSet<>(players.size());
        List<Row> rows = new ArrayList<>(players.size());
        List<RowWidths> rowsWidths = new ArrayList<>(players.size());
        for (PlayerInfo entry : players) {
            UUID id = entry.getProfile().id();
            Component name = overlay.getNameForDisplay(entry);
            int nameWidth = font.width(name);
            widestName = Math.max(widestName, nameWidth);
            Component objective = null;
            int objectiveWidth = 0;
            // -1: no hearts for this player
            int score = -1;
            List<String> statValueText = new ArrayList<>(statColumns.size());
            List<Integer> statValueWidths = new ArrayList<>(statColumns.size());

            // Spectators get no objective, as in vanilla's list
            if (objectiveKind == ObjectiveKind.HEARTS && entry.getGameMode() != GameType.SPECTATOR) {
                ReadOnlyScoreInfo scoreInfo = scoreboard.getPlayerScoreInfo(ScoreHolder.fromGameProfile(entry.getProfile()), displayObjective);
                // A player without a score has 0 health, as in vanilla
                score = scoreInfo != null ? scoreInfo.value() : 0;
                // The first frame of a showing starts the hearts without blinking
                HealthBlink blink = blinks.get(id);
                if (blink == null) {
                    blinks.put(id, new HealthBlink(score));
                }
                else {
                    blink.update(score, tick);
                }

                objectiveWidth = OBJECTIVE_GAP + HEARTS_WIDTH;
                listed.add(id);
            }
            else if (objectiveKind == ObjectiveKind.INTEGER && entry.getGameMode() != GameType.SPECTATOR) {
                ReadOnlyScoreInfo scoreInfo = scoreboard.getPlayerScoreInfo(ScoreHolder.fromGameProfile(entry.getProfile()), displayObjective);
                // A player without a score shows nothing, as in vanilla
                if (scoreInfo != null) {
                    objective = scoreInfo.formatValue(objectiveFormat);
                    objectiveWidth = OBJECTIVE_GAP + spaceWidth + font.width(objective);
                }
            }
            widestObjective = Math.max(widestObjective, objectiveWidth);

            for (StatColumn statColumn : statColumns) {
                OptionalLong clientStat = clientStats.value(id, statColumn.statId());
                String statText = clientStat.isPresent() ? statColumn.format().format(clientStat.getAsLong()) : MISSING;
                statValueWidths.add(font.width(statText));
                statValueText.add(statText);
            }

            rows.add(new Row(entry, name, objective, score, statValueText));
            rowsWidths.add(new RowWidths(nameWidth, objectiveWidth, statValueWidths));
        }
        // Drop the hearts of players no longer listed with hearts, as vanilla does, so a rejoin starts afresh
        blinks.keySet().retainAll(listed);

        // The server's header and footer, wrapped to the list's available width as in vanilla
        PlayerTabOverlayAccessor acc = (PlayerTabOverlayAccessor) overlay;
        Component header = acc.header();
        List<FormattedCharSequence> headerLines = header == null ? List.of() : font.split(header, screenWidth - TabListLayout.SIDE_MARGIN - 2 * TabListLayout.BACKGROUND_BORDER);
        int headerHeight = headerLines.size() * TabListLayout.ROW_HEIGHT;
        Component footer = acc.footer();
        List<FormattedCharSequence> footerLines = footer == null ? List.of() : font.split(footer, screenWidth - TabListLayout.SIDE_MARGIN - 2 * TabListLayout.BACKGROUND_BORDER);
        int footerHeight = footerLines.size() * TabListLayout.ROW_HEIGHT;
        LayoutInput input = new LayoutInput(screenWidth, graphics.guiHeight(), headerHeight, footerHeight, minecraft.getConnection().onlineMode(), rowsWidths, statHeaderWidths, metrics, firstPlayer);
        TabListLayout layout = TabListLayout.compute(input);
        firstPlayer = layout.firstPlayer();

        // One background width for header, list and footer: the widest of them, centred as in vanilla
        int contentWidth = layout.slotWidth();
        for (FormattedCharSequence line : headerLines) {
            contentWidth = Math.max(contentWidth, font.width(line));
        }
        for (FormattedCharSequence line : footerLines) {
            contentWidth = Math.max(contentWidth, font.width(line));
        }

        int backgroundLeft = screenWidth / 2 - contentWidth / 2 - TabListLayout.BACKGROUND_BORDER;
        int backgroundRight = screenWidth / 2 + contentWidth / 2 + TabListLayout.BACKGROUND_BORDER;

        // One scroll for the frame, from the largest overflow of all names, objective values and shown headers, so all scrolling text moves in sync
        int maxOverflow = Math.max(0, widestName - layout.nameWidth());
        maxOverflow = Math.max(maxOverflow, widestObjective - layout.objectiveWidth());
        for (int i = 0; i < layout.statWidths().size(); i++) {
            maxOverflow = Math.max(maxOverflow, statHeaderWidths.get(i) - layout.statWidths().get(i));
        }

        TextScroll scroll = new TextScroll(maxOverflow, nowMillis);

        drawCenteredLines(graphics, font, backgroundLeft, backgroundRight, screenWidth, TabListLayout.TOP_MARGIN + TabListLayout.BACKGROUND_BORDER, headerLines);

        List<Row> shownRows = rows.subList(layout.firstPlayer(), layout.firstPlayer() + layout.shownPlayers());
        List<RowWidths> shownRowsWidths = rowsWidths.subList(layout.firstPlayer(), layout.firstPlayer() + layout.shownPlayers());
        // An empty list draws only the server's header and footer
        if (!shownRows.isEmpty()) {
            drawListBackground(graphics, layout, backgroundLeft, backgroundRight);
            drawHeaderRow(graphics, layout, font, scroll, statHeaderWidths, statColumns);
            for (int r = 0; r < shownRows.size(); r++) {
                Row row = shownRows.get(r);
                RowWidths rowWidths = shownRowsWidths.get(r);
                int y = layout.rowTop(r);
                drawRow(graphics, layout, font, rowBackgroundColor, row, rowWidths, y, scroll, tick, objectiveKind);
            }
            drawMoreRow(graphics, layout, font, rowBackgroundColor);
        }

        drawCenteredLines(graphics, font, backgroundLeft, backgroundRight, screenWidth, layout.footerTop(), footerLines);
    }

    /**
     * Forgets the text measurements, because a resource reload can change the font and the language; the next frame measures again. Called by the loader's reload listener, after the fonts are
     * reloaded.
     */
    public void onResourcesReloaded() {
        statHeader.clear();
        isMetricsStale = true;
    }

    /** Measures the layout's smallest widths and the width of a space with the game's font. */
    private void buildMetrics(Font font) {
        metrics = new LayoutMetrics(font.width(SAMPLE_TEXT_MIN_NAME), font.width(SAMPLE_TEXT_MIN_STAT), font.width(SAMPLE_TEXT_NARROW_STAT));
        spaceWidth = font.width(" ");
        isMetricsStale = false;
    }

    /**
     * The server's header or footer: each line centred on the screen, on the list's dark background, one row height apart. Nothing when there are no lines.
     *
     * @param y the top of the first line
     */
    private void drawCenteredLines(GuiGraphicsExtractor graphics, Font font, int backgroundLeft, int backgroundRight, int screenWidth, int y, List<FormattedCharSequence> lines) {
        if (!lines.isEmpty()) {
            graphics.fill(backgroundLeft, y - 1, backgroundRight, y + lines.size() * TabListLayout.ROW_HEIGHT, LIST_BACKGROUND_COLOR);
            for (FormattedCharSequence line : lines) {
                graphics.text(font, line, screenWidth / 2 - font.width(line) / 2, y, TEXT_COLOR);
                y += TabListLayout.ROW_HEIGHT;
            }
        }
    }

    /** The dark background behind the header row and the rows, from one border pixel above the first of them to the bottom of the last row. */
    private void drawListBackground(GuiGraphicsExtractor graphics, TabListLayout layout, int backgroundLeft, int backgroundRight) {
        graphics.fill(backgroundLeft, (layout.headerRowTop() >= 0 ? layout.headerRowTop() : layout.top()) - TabListLayout.BACKGROUND_BORDER, backgroundRight,
                layout.top() + layout.rowCount() * TabListLayout.ROW_HEIGHT, LIST_BACKGROUND_COLOR);
    }

    /**
     * The stat names above their columns in grey, with a line below. Each name is clipped to its column and scrolls when it is wider. Nothing without a header row, that is, when the layout left out
     * every stat column.
     */
    private void drawHeaderRow(GuiGraphicsExtractor graphics, TabListLayout layout, Font font, TextScroll scroll, List<Integer> statHeaderWidths, List<StatColumn> statColumns) {
        if (layout.headerRowTop() >= 0) {
            for (int i = 0; i < layout.statWidths().size(); i++) {
                int statLeft = layout.statLeft(i);
                graphics.enableScissor(statLeft, layout.headerRowTop(), statLeft + layout.statWidths().get(i), layout.top());
                int offset = scroll.offset(statHeaderWidths.get(i) - layout.statWidths().get(i));
                graphics.text(font, statHeader.get(statColumns.get(i).statId()).component(), statLeft - offset, layout.headerRowTop(), HEADER_TEXT_COLOR);
                graphics.disableScissor();
            }
            graphics.horizontalLine(layout.left(), layout.left() + layout.slotWidth() - 1, layout.top() - 1, HEADER_LINE_COLOR);
        }
    }

    /**
     * One player's slot: background, head in online mode, name, objective, stat values and ping.
     *
     * @param rowBackgroundColor the row background after the player's text-background setting
     * @param y the row's top
     */
    private void drawRow(GuiGraphicsExtractor graphics, TabListLayout layout, Font font, int rowBackgroundColor, Row row, RowWidths rowWidths, int y, TextScroll scroll, long tick,
            ObjectiveKind objectiveKind) {
        PlayerInfo info = row.info();
        boolean isSpectator = info.getGameMode() == GameType.SPECTATOR;

        // 8 of the row's 9 pixels, so a line of the list's background shows between rows, as in vanilla
        graphics.fill(layout.left(), y, layout.left() + layout.slotWidth(), y + 8, rowBackgroundColor);

        // Heads only on a server in online mode, as in vanilla's list
        if (layout.showsHeads()) {
            // Upside down when the player's model in the world is, as in vanilla's list
            Player player = minecraft.level.getPlayerByUUID(info.getProfile().id());
            boolean flip = player != null && AvatarRenderer.isPlayerUpsideDown(player);
            PlayerFaceExtractor.extractRenderState(graphics, info.getSkin().body().texturePath(), layout.left(), y, 8, info.showHat(), flip, -1);
        }

        // The name, clipped to its column; a wider one scrolls
        int nameLeft = layout.nameLeft();
        graphics.enableScissor(nameLeft, y, nameLeft + layout.nameWidth(), y + TabListLayout.ROW_HEIGHT);
        graphics.text(font, row.name(), nameLeft - scroll.offset(rowWidths.nameWidth() - layout.nameWidth()), y, isSpectator ? SPECTATOR_TEXT_COLOR : TEXT_COLOR);
        graphics.disableScissor();

        if (objectiveKind == ObjectiveKind.HEARTS && !isSpectator) {
            drawHeartObjective(graphics, layout, font, y, row.score(), blinks.get(info.getProfile().id()), tick);
        }
        else if (objectiveKind == ObjectiveKind.INTEGER && !isSpectator) {
            drawNumberObjective(graphics, layout, font, rowWidths, y, scroll, row.objective());
        }
        drawStats(graphics, layout, font, row, rowWidths, y);
        drawPing(graphics, layout, y, info.getLatency());
    }

    /** "+N more" in the last row, in place of a player, centred in grey; nothing when every player fits. */
    private void drawMoreRow(GuiGraphicsExtractor graphics, TabListLayout layout, Font font, int rowBackgroundColor) {
        if (layout.morePlayers() > 0) {
            int y = layout.rowTop(layout.shownPlayers());
            graphics.fill(layout.left(), y, layout.left() + layout.slotWidth(), y + 8, rowBackgroundColor);
            Component more = Component.translatable("scoreline.tablist.more_players", layout.morePlayers());
            int x = layout.left() + (layout.slotWidth() - font.width(more)) / 2;
            graphics.text(font, more, x, y, HEADER_TEXT_COLOR);
        }
    }

    /**
     * A number objective, right-aligned in its column as in vanilla's list, clipped to the column. A value wider than the column scrolls.
     *
     * @param objective the formatted score, or null for a player without a score
     */
    private void drawNumberObjective(GuiGraphicsExtractor graphics, TabListLayout layout, Font font, RowWidths rowWidths, int y, TextScroll scroll, @Nullable Component objective) {
        if (objective != null) {
            int objectiveLeft = layout.objectiveLeft();
            int textWidth = font.width(objective);
            int overflow = rowWidths.objectiveWidth() - layout.objectiveWidth();
            // Right-aligned when it fits. Wider, it is moved right by its overflow, so it starts where a fitting value would (after gap and space) and the scroll brings its end into view
            int x = objectiveLeft + layout.objectiveWidth() - textWidth + Math.max(0, overflow) - scroll.offset(overflow);
            graphics.enableScissor(objectiveLeft, y, objectiveLeft + layout.objectiveWidth(), y + TabListLayout.ROW_HEIGHT);
            graphics.text(font, objective, x, y, TEXT_COLOR);
            graphics.disableScissor();
        }
    }

    /** The stat values, each right-aligned in its column; only the columns the layout kept. */
    private void drawStats(GuiGraphicsExtractor graphics, TabListLayout layout, Font font, Row row, RowWidths rowWidths, int y) {
        for (int c = 0; c < layout.statWidths().size(); c++) {
            String value = row.stats().get(c);
            int valueWidth = rowWidths.valueWidths().get(c);
            int x = layout.statLeft(c) + layout.statWidths().get(c) - valueWidth;
            graphics.text(font, value, x, y, TEXT_COLOR);
        }
    }

    /**
     * A health objective as vanilla's list draws it ({@code PlayerTabOverlay.extractTablistScore}), with the same sprites, so the hearts look the same: one heart per two health, at least 10
     * containers, squeezed together when the column is narrow, and the health as coloured text when even that does not fit. After a change the containers blink and the lost health flashes white.
     *
     * @param score the current health, in half hearts
     * @param blink this player's blinking, already updated with {@code score} this frame
     * @param tick the HUD's tick, for the blinking
     */
    private void drawHeartObjective(GuiGraphicsExtractor graphics, TabListLayout layout, Font font, int y, int score, HealthBlink blink, long tick) {
        int left = layout.objectiveLeft() + OBJECTIVE_GAP;
        int right = layout.objectiveLeft() + layout.objectiveWidth();
        int displayed = blink.displayedValue();
        boolean isBlinking = blink.isBlinking(tick);

        // Hearts that are at least half full; the larger value, so lost hearts stay while they blink
        int fullHearts = Mth.positiveCeilDiv(Math.max(score, displayed), 2);
        // At least 10 slots; those after fullHearts show only the empty container
        int heartsToRender = Math.max(score, Math.max(displayed, 20)) / 2;

        if (fullHearts > 0) {
            // Overlapping when 10 or more hearts do not fit side by side; at most a heart's width apart
            int widthPerHeart = Mth.floor(Math.min((float) (right - left - 4) / heartsToRender, 9.0F));
            if (widthPerHeart <= 3) {
                // Too narrow for hearts: health as text, from red to green, centred
                float pct = Mth.clamp(score / 20.0F, 0.0F, 1.0F);
                int color = (int) ((1.0F - pct) * 255.0F) << 16 | (int) (pct * 255.0F) << 8;
                float hearts = score / 2.0F;
                Component hpText = Component.translatable("multiplayer.player.list.hp", hearts);
                Component text = right - font.width(hpText) >= left ? hpText : Component.literal(Float.toString(hearts));
                graphics.text(font, text, (right + left - font.width(text)) / 2, y, ARGB.opaque(color));
            }
            else {
                Identifier container = isBlinking ? HEART_CONTAINER_BLINKING_SPRITE : HEART_CONTAINER_SPRITE;
                for (int heart = fullHearts; heart < heartsToRender; heart++) {
                    graphics.blitSprite(RenderPipelines.GUI_TEXTURED, container, left + heart * widthPerHeart, y, 9, 9);
                }
                for (int heart = 0; heart < fullHearts; heart++) {
                    int x = left + heart * widthPerHeart;
                    graphics.blitSprite(RenderPipelines.GUI_TEXTURED, container, x, y, 9, 9);
                    // The health that was lost flashes white
                    if (isBlinking) {
                        if (heart * 2 + 1 < displayed) {
                            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_FULL_BLINKING_SPRITE, x, y, 9, 9);
                        }
                        if (heart * 2 + 1 == displayed) {
                            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_HALF_BLINKING_SPRITE, x, y, 9, 9);
                        }
                    }
                    // The current health on top; above 10 hearts, vanilla's absorbing sprites
                    if (heart * 2 + 1 < score) {
                        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, heart >= 10 ? HEART_ABSORBING_FULL_BLINKING_SPRITE : HEART_FULL_SPRITE, x, y, 9, 9);
                    }
                    if (heart * 2 + 1 == score) {
                        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, heart >= 10 ? HEART_ABSORBING_HALF_BLINKING_SPRITE : HEART_HALF_SPRITE, x, y, 9, 9);
                    }
                }
            }
        }
    }

    /**
     * The ping icon at the slot's right edge, with vanilla's thresholds.
     *
     * @param latency the player's latency in milliseconds; negative while it is not known
     */
    private void drawPing(GuiGraphicsExtractor graphics, TabListLayout layout, int y, int latency) {
        Identifier sprite;

        if (latency < 0) {
            sprite = PING_UNKNOWN_SPRITE;
        }
        else if (latency < 150) {
            sprite = PING_5_SPRITE;
        }
        else if (latency < 300) {
            sprite = PING_4_SPRITE;
        }
        else if (latency < 600) {
            sprite = PING_3_SPRITE;
        }
        else if (latency < 1000) {
            sprite = PING_2_SPRITE;
        }
        else {
            sprite = PING_1_SPRITE;
        }
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, layout.pingLeft(), y, 10, 8);
    }

    /**
     * Tells the client that the list is drawn this frame, so it asks for stats only while the list shows. When the list has just opened, the hearts of the last showing are dropped, so changes made
     * while it was closed do not blink.
     */
    private void reportFrame() {
        if (client.onTabViewDrawn()) {
            blinks.clear();
        }
    }

    /** The listed players, sorted with the {@link TabListOrder}. */
    private List<PlayerInfo> players() {
        // The order compares ListedPlayers, plain-Java copies of what it needs, so it can be unit tested; each keeps its PlayerInfo for drawing
        record Entry(ListedPlayer player, PlayerInfo info) {}
        Collection<PlayerInfo> online = minecraft.player.connection.getListedOnlinePlayers();
        List<Entry> playerEntries = new ArrayList<>(online.size());
        for (PlayerInfo playerInfo : online) {
            playerEntries.add(new Entry(new ListedPlayer(playerInfo.getProfile().id(), playerInfo.getTabListOrder(), playerInfo.getGameMode() == GameType.SPECTATOR,
                    playerInfo.getTeam() == null ? "" : playerInfo.getTeam().getName(), playerInfo.getProfile().name()), playerInfo));
        }
        playerEntries.sort((a, b) -> order.compare(a.player(), b.player()));

        List<PlayerInfo> sorted = new ArrayList<>(playerEntries.size());
        for (Entry entry : playerEntries) {
            sorted.add(entry.info());
        }
        return sorted;
    }

    /**
     * What one player's slot shows, besides the widths in its {@link RowWidths}.
     *
     * @param info the player's entry in the client's player list
     * @param name the display name, with team prefix and colours, as vanilla's list shows it
     * @param objective the formatted score of a number objective, or null (no number objective, a spectator, or no score)
     * @param score the health in half hearts for a health objective, or −1 when the player has no hearts
     * @param stats the formatted value of each stat column, "–" where there is none
     */
    record Row(PlayerInfo info, Component name, @Nullable Component objective, int score, List<String> stats) {}

    /** A text and its width in the game's font, measured once. */
    record ComponentEntry(Component component, int width) {}

    /** How the list's objective is drawn. */
    enum ObjectiveKind {
        /** No objective, or one the list does not draw. */
        NONE,
        /** Health as hearts. */
        HEARTS,
        /** A number, in the objective's number format. */
        INTEGER;

        /**
         * How the list draws an objective.
         *
         * @param displayObjective the objective shown in the list, or null
         * @return how the list draws it; {@link #NONE} without one
         */
        public static ObjectiveKind getKind(@Nullable Objective displayObjective) {
            if (displayObjective == null) {
                return NONE;
            }

            if (displayObjective.getRenderType() == ObjectiveCriteria.RenderType.HEARTS) {
                return HEARTS;
            }
            if (displayObjective.getRenderType() == ObjectiveCriteria.RenderType.INTEGER) {
                return INTEGER;
            }

            return NONE;
        }
    }
}
