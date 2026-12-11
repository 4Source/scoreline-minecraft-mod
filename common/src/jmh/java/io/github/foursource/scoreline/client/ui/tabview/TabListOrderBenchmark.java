package io.github.foursource.scoreline.client.ui.tabview;

import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * One comparison of vanilla's order, which sorting the TAB list runs about n log n times per frame. The frame's own benchmark has players that differ early, so the comparison where every rule ties is
 * measured here.
 */
@State(Scope.Thread)
public class TabListOrderBenchmark {
    /** Players of a plain server: order 0, no team, not spectators; the names differ in the first character. */
    private PlayerEntry<String> typicalA;
    private PlayerEntry<String> typicalB;

    /** Same order, mode and 16-character team; 16-character names equal except the last character, and in a different case, so every rule ties until there. */
    private PlayerEntry<String> tiedA;
    private PlayerEntry<String> tiedB;

    @Setup
    public void setUp() {
        typicalA = entry(1, "", "Alex_1234");
        typicalB = entry(2, "", "Steve_99");

        String team = "builders_of_mars";
        tiedA = entry(3, team, "MinecraftPlayerA");
        tiedB = entry(4, team, "minecraftplayerB");
        // With the last characters equal the pair must compare 0, so the comparison really runs to the names' end
        PlayerEntry<String> tiedSameEnd = entry(5, team, "minecraftplayerA");
        if (TabListOrder.compareVanilla(tiedA, tiedSameEnd) != 0 || TabListOrder.compareVanilla(tiedA, tiedB) == 0) {
            throw new IllegalStateException("the worst pair should differ only in the last character of the name");
        }
    }

    /**
     * The entry of a player with tab-list order 0, not a spectator, with the profile name as display name.
     *
     * @param id the low bits of the player's UUID
     * @param teamName the team's name, or {@code ""} without a team
     * @param profileName the profile name
     * @return the entry, with latency 0, health 0 and no number
     */
    private static PlayerEntry<String> entry(long id, String teamName, String profileName) {
        return new PlayerEntry<>(new UUID(0, id), 0, false, teamName, profileName, new MeasuredText<>(profileName, profileName.length()), 0, 0, null);
    }

    // B-07: a rule that allocates per comparison (a key copied with toLowerCase, the order boxed), paid n log n times per frame
    @Benchmark
    public int b07_compareTypical() {
        return TabListOrder.compareVanilla(typicalA, typicalB);
    }

    // B-08: names or team names compared through a lowercase copy, or with more than one pass over the characters
    @Benchmark
    public int b08_compareAllTied() {
        return TabListOrder.compareVanilla(tiedA, tiedB);
    }
}
