package io.github.foursource.scoreline.client.ui.tabview;

import java.util.List;
import java.util.UUID;

/**
 * One sorted player as the cells of its row, as {@link TabListState} decided them. Each cell carries what it needs to be drawn; the layout says where.
 *
 * @param <T> the type of the texts the game draws
 * @param player the player's UUID, for the head
 * @param name the display name
 * @param isSpectator whether the player is a spectator, whose name vanilla draws faded
 * @param objective what the objective's column shows; {@link ObjectiveCell#empty()} for a spectator and without an objective
 * @param stats one value per stat column, the one {@link TabListState#MISSING} text where the server sent none; also for columns the layout left out
 * @param ping the ping icon for the player's latency
 */
public record FrameRow<T>(UUID player, MeasuredText<T> name, boolean isSpectator, ObjectiveCell<T> objective, List<MeasuredText<T>> stats, ListSprite ping) {

}
