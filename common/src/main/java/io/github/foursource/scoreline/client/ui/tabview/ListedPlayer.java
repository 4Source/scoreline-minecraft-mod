package io.github.foursource.scoreline.client.ui.tabview;

import java.util.UUID;

/**
 * What the TAB list's order and view need of one player the server lists.
 * <p>
 * Plain Java, so the order can be tested without a running game. The view builds one per listed player each frame, from the client's copy of the player list.
 *
 * @param id the player's profile ID; the key for the player's stat values
 * @param tabListOrder the order the server set for the list; higher is listed first
 * @param isSpectator whether the player is in spectator mode
 * @param teamName the name of the player's team, or {@code ""} for a player without a team
 * @param profileName the player's profile name, not the display name with prefixes and colors
 */
public record ListedPlayer(UUID id, int tabListOrder, boolean isSpectator, String teamName, String profileName) {

}
