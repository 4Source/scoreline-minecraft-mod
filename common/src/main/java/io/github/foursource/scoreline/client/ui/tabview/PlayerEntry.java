package io.github.foursource.scoreline.client.ui.tabview;

import org.jspecify.annotations.Nullable;

/**
 * One listed player as the reader read it this frame: who it is and its texts, already measured.
 *
 * @param <T> the type of the texts the game draws
 * @param player what the order and the stat lookup need of the player
 * @param name the display name, with prefixes and colours
 * @param latencyMillis the ping in milliseconds; negative while unknown
 * @param health the score of a health objective; 0 without a score, as in vanilla; unused for other objectives
 * @param number the formatted score of a number objective; {@code null} without such an objective or without a score
 */
public record PlayerEntry<T>(ListedPlayer player, MeasuredText<T> name, int latencyMillis, int health, @Nullable MeasuredText<T> number) {

}
