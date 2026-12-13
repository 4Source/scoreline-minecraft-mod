package io.github.foursource.scoreline.client.ui.tabview;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

/**
 * One listed player as the reader read it this frame: who it is and its texts, already measured.
 *
 * @param <T> the type of the texts the game draws
 * @param id the player's profile ID; the key for the player's stat values
 * @param tabListOrder the order the server set for the list; higher is listed first
 * @param isSpectator whether the player is in spectator mode
 * @param teamName the name of the player's team, or {@code ""} for a player without a team
 * @param profileName the player's profile name, not the display name with prefixes and colors
 * @param name the display name, with prefixes and colours
 * @param latencyMillis the ping in milliseconds; negative while unknown
 * @param health the score of a health objective; 0 without a score, as in vanilla; unused for other objectives
 * @param number the formatted score of a number objective; {@code null} without such an objective or without a score
 */
public record PlayerEntry<T>(UUID id, int tabListOrder, boolean isSpectator, String teamName, String profileName, MeasuredText<T> name, int latencyMillis, int health,
        @Nullable MeasuredText<T> number) {

}
