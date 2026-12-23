package io.github.foursource.scoreline.client.ui.tabview;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.StatValueFormatter;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.client.ui.text.StatFormatters;
import io.github.foursource.scoreline.net.wire.StatText;

/**
 * Decides each frame of the TAB list from what the reader read: the order, each row's cells (stat values, objective, ping), the hearts' blinking, the layout and one scroll for all text that does not
 * fit.
 * <p>
 * Plain Java, so every decision the list makes per frame is unit tested and measured by the benchmarks exactly as the game runs it. The reader only fills the {@link FrameInput}; the painter only
 * draws the {@link TabListFrame}. Between frames it keeps one {@link HealthBlink} per player with hearts and the first player the last layout showed. Runs on the client thread only.
 */
public class TabListState {
    /** What a cell without a value shows. Made into one text per frame, which every missing cell shares. */
    public static final String MISSING = "–";
    /** The hearts of every player listed with a health objective, kept while the list stays open, so a drop can blink. */
    private final Map<UUID, HealthBlink> blinks;
    /** The stat cells' texts, kept while the list stays open. */
    private final StatCellTexts cellTexts = new StatCellTexts();
    /** Tells whether a frame opens the list, whether the server can fill stat columns, and gives their values. */
    private final ScorelineClient client;
    /** Picks each stat column's formatter from the player's settings, once per frame. */
    private final StatFormatters formatters;
    /** The order the rows are listed in. */
    private final Comparator<PlayerEntry<?>> order;
    /** The player's chosen columns and header style, read each frame. */
    private final ClientSettings settings;
    /** Finds a stat's column by its ID; empty for a stat neither the game nor the server has. */
    private final Function<String, Optional<StatColumn>> lookUp;
    /** The first player shown: the last frame's layout clamped it, and {@link #onScroll} moves it, possibly past an end until the next frame clamps it again. */
    private int firstPlayer;
    /** The known columns among {@link #statColumnsCachedSource}, in their order. */
    private @Nullable List<StatColumn> statColumnsCached;
    /** The chosen stat IDs {@link #statColumnsCached} was made from; null until the columns are first needed, and again after {@link #forgetColumns()}. */
    private @Nullable List<String> statColumnsCachedSource;

    /**
     * Creates the state with no hearts kept and the list scrolled to the top.
     *
     * @param client the client side of the protocol, which knows whether the server has Scoreline and the stat values
     * @param settings the client's settings, for the chosen columns and the header style
     * @param lookUp finds a stat's column by its ID; empty for a stat neither the game nor the server has, whose column is left out
     * @param formatters picks the formatter for each stat column's format
     * @param order the order the rows are listed in
     */
    public TabListState(ScorelineClient client, ClientSettings settings, Function<String, Optional<StatColumn>> lookUp, StatFormatters formatters, Comparator<PlayerEntry<?>> order) {
        this.client = client;
        this.formatters = formatters;
        this.order = order;
        this.blinks = new HashMap<>();
        this.settings = settings;
        this.lookUp = lookUp;
    }

    /**
     * Decides one frame and reports it drawn to the client, so the client knows the list is shown.
     *
     * @param <T> the type of the texts the game draws
     * @param input everything the frame reads; its player list is left as it is
     * @return the frame to draw
     */
    public <T> TabListFrame<T> decideFrame(FrameInput<T> input) {
        // One text for every cell without a value, so a missing value costs no new text
        MeasuredText<T> missingText = input.texts().literal(MISSING);
        // Read each frame, so a style change shows in the next one
        ColumnHeaderStyle headerStyle = settings.get(ClientSettings.HEADER_STYLE);
        TabListTexts<T> texts = input.texts();
        // Made once per frame, not per column: they need this frame's texts
        Function<StatText, MeasuredText<T>> translate = texts::translatable;
        BiFunction<StatText, StatText, MeasuredText<T>> nameAndType = (name, type) -> texts.translatableOfTexts(StatColumn.NAME_AND_TYPE_KEY, name, type);

        // A frame that opens the list starts the hearts afresh, as vanilla does, so a change made while it was closed does not blink, and starts at the top
        if (client.onTabViewDrawn()) {
            blinks.clear();
            cellTexts.clear();
            firstPlayer = 0;
        }

        // No columns without a hello; each header in the player's language
        List<StatColumn> shown = shownStatColumns();
        List<MeasuredText<T>> statHeaders = new ArrayList<>(shown.size());
        List<Integer> statHeaderWidths = new ArrayList<>(shown.size());
        List<StatValueFormatter> statValueFormatters = new ArrayList<>(shown.size());
        List<String> headerIcons = new ArrayList<>(shown.size());
        for (StatColumn statColumn : shown) {
            MeasuredText<T> header = statColumn.header(headerStyle, translate, nameAndType);
            boolean showsIcon = statColumn.shouldShowIcon(headerStyle);
            statHeaders.add(header);
            headerIcons.add(showsIcon ? statColumn.iconItemId() : "");
            // The icon stands before the text, so the column needs room for both
            statHeaderWidths.add(header.width() + (showsIcon ? TabListLayout.HEADER_ICON_WIDTH : 0));
            statValueFormatters.add(formatters.formatterFor(statColumn.format()));
        }

        // A copy, so the caller's list keeps its order
        List<PlayerEntry<T>> players = new ArrayList<>(input.players());
        players.sort(order);
        cellTexts.startFrame(texts, players);

        long tick = input.tick();
        int widestName = 0;
        int widestObjective = 0;
        final int objectiveHeaderWidth = input.objectiveHeader() != null ? input.objectiveHeader().width() + ObjectiveCell.GAP : 0;
        List<FrameRow<T>> frameRows = new ArrayList<>(players.size());
        Set<UUID> listed = new HashSet<>(players.size());
        List<RowWidths> rowsWidths = new ArrayList<>(players.size());
        for (PlayerEntry<T> playerEntry : players) {
            UUID id = playerEntry.id();
            List<MeasuredText<T>> stats = new ArrayList<>(shown.size());
            List<Integer> statsWidths = new ArrayList<>(shown.size());
            StatCellTexts.Row cells = cellTexts.row(id, shown.size());
            widestName = Math.max(widestName, playerEntry.name().width());

            // One text per column, also for columns the layout may leave out; "–" where the server sent no value. Only a changed value makes a new text
            for (int c = 0; c < shown.size(); c++) {
                StatColumn statColumn = shown.get(c);
                OptionalLong clientStat = client.getStats().value(id, statColumn.statId());
                MeasuredText<T> statText = clientStat.isPresent() ? cells.text(c, clientStat.getAsLong(), statValueFormatters.get(c), texts) : missingText;
                stats.add(statText);
                statsWidths.add(statText.width());
            }

            ObjectiveCell<T> objective = ObjectiveCell.empty();
            // Spectators get no objective, as in vanilla's list
            if (!playerEntry.isSpectator()) {
                switch (input.objectiveKind()) {
                case HEARTS:
                    // A player new to the list starts without blinking; one already in it blinks when the health changes
                    HealthBlink blink = blinks.get(id);
                    if (blink == null) {
                        blink = new HealthBlink(playerEntry.health());
                        blinks.put(id, blink);
                    }
                    else {
                        blink.update(playerEntry.health(), tick);
                    }
                    listed.add(id);
                    objective = new ObjectiveCell.Hearts<>(playerEntry.health(), blink.displayedValue(), blink.isBlinking(tick));
                    break;
                case INTEGER:
                    MeasuredText<T> number = playerEntry.number();
                    // A blank number format (width 0) gets no column, as in vanilla
                    if (number != null && number.width() > 0) {
                        objective = new ObjectiveCell.Score<>(number, ObjectiveCell.GAP + input.spaceWidth());
                    }
                    break;
                case NONE:
                    break;
                }
            }

            widestObjective = Math.max(widestObjective, objective.width());

            ListSprite pingSprite = ListSprite.forPing(playerEntry.latencyMillis());

            RowWidths rowWidths = new RowWidths(playerEntry.name().width(), objective.width(), statsWidths);
            rowsWidths.add(rowWidths);
            frameRows.add(new FrameRow<>(id, playerEntry.name(), playerEntry.isSpectator(), objective, stats, pingSprite));
        }
        // Drop the hearts of players no longer listed with hearts, as vanilla does, so a rejoin starts afresh
        blinks.keySet().retainAll(listed);

        // The server's lines are one row height apart, as the painter draws them; the kept first player stays where it was, clamped by the layout
        LayoutInput layoutInput = new LayoutInput(input.screenWidth(), input.screenHeight(), input.serverHeader().size() * TabListLayout.ROW_HEIGHT,
                input.serverFooter().size() * TabListLayout.ROW_HEIGHT, input.showHeads(), rowsWidths, statHeaderWidths, objectiveHeaderWidth, input.metrics(), firstPlayer);
        TabListLayout layout = TabListLayout.compute(layoutInput);
        firstPlayer = layout.firstPlayer();

        // One scroll for the frame, from the largest overflow of all names, objective values and shown headings, so all scrolling text moves in sync.
        // The objective's heading counts only when the layout shows it, so a hidden one does not lengthen the scroll
        int maxOverflow = Math.max(0, widestName - layout.nameWidth());
        maxOverflow = Math.max(maxOverflow, widestObjective - layout.objectiveWidth());
        if (layout.hasObjectiveHeader()) {
            maxOverflow = Math.max(maxOverflow, objectiveHeaderWidth - layout.objectiveWidth());
        }
        for (int i = 0; i < layout.statWidths().size(); i++) {
            maxOverflow = Math.max(maxOverflow, statHeaderWidths.get(i) - layout.statWidths().get(i));
        }

        TextScroll scroll = new TextScroll(maxOverflow, input.nowMillis());

        return new TabListFrame<>(input.screenWidth(), layout, scroll, frameRows, statHeaders, headerIcons, input.objectiveHeader(), input.serverHeader(), input.serverFooter());
    }

    /**
     * Moves the shown list with the mouse wheel, one row per step. The next frame's layout keeps it within bounds, so scrolling past either end does nothing.
     *
     * @param wheel the wheel's steps; positive for up, which moves toward the first player
     * @return {@code true} if the list is shown and took the wheel, also when it cannot move further; {@code false} leaves the wheel to the game
     */
    public boolean onScroll(int wheel) {
        if (client.isTabViewShown()) {
            firstPlayer -= wheel;
            return true;
        }
        return false;
    }

    /** Forgets the stat cells' texts, so the next frame makes and measures them again. Call it when the font changed; a changed value or time format needs no call. */
    public void forgetTexts() {
        cellTexts.clear();
    }

    /** Forgets the looked-up stat columns, so the next frame looks them up again. Call it when a stat ID may have another answer than before; a change of the chosen columns needs no call. */
    public void forgetColumns() {
        statColumnsCachedSource = null;
    }

    /**
     * Whether the list has at least one stat column, so it is worth showing also to a player who is alone in their own world, where vanilla hides it.
     *
     * @return {@code true} if the server sent a hello and the game or the server knows the stat of at least one chosen column
     */
    public boolean hasStatColumns() {
        return !shownStatColumns().isEmpty();
    }

    /**
     * The stat columns the list has at the moment. The layout may still leave some out on a narrow screen.
     *
     * @return the known columns in the chosen order; none without a hello, as only a server with Scoreline can fill them
     */
    private List<StatColumn> shownStatColumns() {
        return client.hasServerHello() ? getOrComputeStatColumns() : List.of();
    }

    /**
     * The stat columns to show. Looked up again only when the chosen IDs changed or after {@link #forgetColumns()}, so a frame normally does no lookup.
     *
     * @return the known columns in the chosen order; an unknown stat is left out
     */
    private List<StatColumn> getOrComputeStatColumns() {
        // By identity: the settings return the same list until the columns change
        if (statColumnsCachedSource != settings.statColumnIds()) {
            statColumnsCachedSource = settings.statColumnIds();
            statColumnsCached = new ArrayList<>(statColumnsCachedSource.size());

            for (String statId : statColumnsCachedSource) {
                Optional<StatColumn> statColumn = lookUp.apply(statId);
                if (statColumn.isPresent()) {
                    statColumnsCached.add(statColumn.get());
                }
            }
        }

        return statColumnsCached;
    }
}
