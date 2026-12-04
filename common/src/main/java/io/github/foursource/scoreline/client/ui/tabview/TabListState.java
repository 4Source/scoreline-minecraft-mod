package io.github.foursource.scoreline.client.ui.tabview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

import io.github.foursource.scoreline.client.ScorelineClient;
import io.github.foursource.scoreline.client.StatValueFormatter;
import io.github.foursource.scoreline.client.ui.text.StatFormatters;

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
    /** Tells whether a frame opens the list, whether the server can fill stat columns, and gives their values. */
    private final ScorelineClient client;
    /** Picks each stat column's formatter from the player's settings, once per frame. */
    private final StatFormatters formatters;
    /** The order the rows are listed in. */
    private final TabListOrder order;
    /** The stat columns shown after a valid hello, in their order. */
    private final List<StatColumn> statColumns;
    /** The first player shown, as the last frame's layout clamped it; scrolling (v0.5) will change it. */
    private int firstPlayer;

    /**
     * Creates the state with no hearts kept and the list scrolled to the top.
     *
     * @param client the client side of the protocol, which knows whether the server has Scoreline and the stat values
     * @param formatters picks the formatter for each stat column's kind of value
     * @param order the order the rows are listed in
     * @param statColumns the stat columns to show once the server has sent a valid hello, in their order
     */
    public TabListState(ScorelineClient client, StatFormatters formatters, TabListOrder order, List<StatColumn> statColumns) {
        this.client = client;
        this.formatters = formatters;
        this.order = order;
        this.blinks = new HashMap<>();
        this.statColumns = List.copyOf(statColumns);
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

        // A frame that opens the list starts the hearts afresh, as vanilla does, so a change made while it was closed does not blink
        if (client.onTabViewDrawn()) {
            blinks.clear();
        }

        // No columns without a hello; each header in the player's language
        List<StatColumn> shown = client.hasServerHello() ? statColumns : List.of();
        List<MeasuredText<T>> statHeaders = new ArrayList<>(shown.size());
        List<Integer> statHeaderWidths = new ArrayList<>(shown.size());
        List<StatValueFormatter> statValueFormatters = new ArrayList<>(shown.size());
        for (StatColumn statColumn : shown) {
            MeasuredText<T> header = input.texts().translatable(statColumn.translationKey());
            statHeaders.add(header);
            statHeaderWidths.add(header.width());
            statValueFormatters.add(formatters.formatterFor(statColumn.kind()));
        }

        // A copy, so the caller's list keeps its order
        List<PlayerEntry<T>> players = new ArrayList<>(input.players());
        players.sort((a, b) -> order.compare(a.player(), b.player()));

        long tick = input.tick();
        int widestName = 0;
        int widestObjective = 0;
        final int objectiveHeaderWidth = input.objectiveHeader() != null ? input.objectiveHeader().width() + ObjectiveCell.GAP : 0;
        List<FrameRow<T>> frameRows = new ArrayList<>(players.size());
        Set<UUID> listed = new HashSet<>(players.size());
        List<RowWidths> rowsWidths = new ArrayList<>(players.size());
        for (PlayerEntry<T> playerEntry : players) {
            UUID id = playerEntry.player().id();
            List<MeasuredText<T>> stats = new ArrayList<>(shown.size());
            List<Integer> statsWidths = new ArrayList<>(shown.size());
            widestName = Math.max(widestName, playerEntry.name().width());

            // One text per column, also for columns the layout may leave out; "–" where the server sent no value
            for (int c = 0; c < shown.size(); c++) {
                StatColumn statColumn = shown.get(c);
                OptionalLong clientStat = client.getStats().value(id, statColumn.statId());
                MeasuredText<T> statText = clientStat.isPresent() ? input.texts().literal(statValueFormatters.get(c).format(clientStat.getAsLong())) : missingText;
                stats.add(statText);
                statsWidths.add(statText.width());
            }

            ObjectiveCell<T> objective = ObjectiveCell.empty();
            // Spectators get no objective, as in vanilla's list
            if (!playerEntry.player().isSpectator()) {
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
            frameRows.add(new FrameRow<>(id, playerEntry.name(), playerEntry.player().isSpectator(), objective, stats, pingSprite));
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

        return new TabListFrame<>(input.screenWidth(), layout, scroll, frameRows, statHeaders, input.objectiveHeader(), input.serverHeader(), input.serverFooter());
    }
}
