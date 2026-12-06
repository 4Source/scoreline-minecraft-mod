package io.github.foursource.scoreline.client.ui.tabview;

import java.util.List;

import io.github.foursource.scoreline.client.ui.text.StatValueKind;
import io.github.foursource.scoreline.net.Protocol;

/**
 * One stat column of the TAB list: which stat it shows, the name in its header and how its values are written.
 * <p>
 * Plain Java, so it can be tested without a running game. The header is looked up from {@link #translationKey()} at draw time, so it follows the game's language.
 *
 * @param statId the stat's ID as the protocol carries it, for example {@link Protocol#PLAY_TIME}
 * @param translationKey the key of the stat's name, as on vanilla's statistics screen, for example {@code stat.minecraft.play_time}
 * @param kind what kind of value the column holds, which decides how it is written
 */
public record StatColumn(String statId, String translationKey, StatValueKind kind) {
    /**
     * The columns the TAB list shows: playtime, then deaths. The client requests exactly their stats, {@link #FIXED_STAT_IDS}.
     */
    public static final List<StatColumn> FIXED = List.of(custom(Protocol.PLAY_TIME, StatValueKind.TIME), custom(Protocol.DEATHS, StatValueKind.COUNT));

    /**
     * The stat IDs of {@link #FIXED}, in the columns' order: what the client requests, so request and columns cannot drift apart.
     */
    public static final List<String> FIXED_STAT_IDS = FIXED.stream().map(StatColumn::statId).toList();

    /**
     * Builds the column of a general ("custom") stat and derives its translation key from the ID, the way vanilla's statistics screen names it.
     * <p>
     * Example: {@code minecraft.custom:minecraft.play_time} becomes {@code stat.minecraft.play_time}.
     *
     * @param statId the stat's ID, of the form {@code <type>:<namespace>.<path>}
     * @param kind what kind of value the column holds
     * @return the column
     * @throws IllegalArgumentException if the ID is not of the form {@code <type>:<namespace>.<path>}
     */
    public static StatColumn custom(String statId, StatValueKind kind) {
        // The stat type comes before the colon; the stat's identifier follows it.
        int colonIndex = statId.indexOf(':');
        // The identifier already has its ':' replaced by '.', as vanilla does for the key (minecraft:play_time -> minecraft.play_time).
        String name = statId.substring(colonIndex + 1);
        // Without a type or a namespace the key would not exist, and the header would show the raw key.
        if (colonIndex == -1 || !name.contains(".")) {
            throw new IllegalArgumentException("Not a stat ID of the form <type>:<namespace>.<path>: " + statId);
        }
        return new StatColumn(statId, "stat." + name, kind);
    }
}
