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
public class VanillaTabListOrderBenchmark {
    private VanillaTabListOrder order;

    /** Players of a plain server: order 0, no team, not spectators; the names differ in the first character. */
    private ListedPlayer typicalA;
    private ListedPlayer typicalB;

    /** Same order, mode and 16-character team; 16-character names equal except the last character, and in a different case, so every rule ties until there. */
    private ListedPlayer tiedA;
    private ListedPlayer tiedB;

    @Setup
    public void setUp() {
        order = new VanillaTabListOrder();
        typicalA = new ListedPlayer(new UUID(0, 1), 0, false, "", "Alex_1234");
        typicalB = new ListedPlayer(new UUID(0, 2), 0, false, "", "Steve_99");

        String team = "builders_of_mars";
        tiedA = new ListedPlayer(new UUID(0, 3), 0, false, team, "MinecraftPlayerA");
        tiedB = new ListedPlayer(new UUID(0, 4), 0, false, team, "minecraftplayerB");
        // With the last characters equal the pair must compare 0, so the comparison really runs to the names' end
        ListedPlayer tiedSameEnd = new ListedPlayer(new UUID(0, 5), 0, false, team, "minecraftplayerA");
        if (order.compare(tiedA, tiedSameEnd) != 0 || order.compare(tiedA, tiedB) == 0) {
            throw new IllegalStateException("the worst pair should differ only in the last character of the name");
        }
    }

    // B-07: a rule that allocates per comparison (a key copied with toLowerCase, the order boxed), paid n log n times per frame
    @Benchmark
    public int b07_compareTypical() {
        return order.compare(typicalA, typicalB);
    }

    // B-08: names or team names compared through a lowercase copy, or with more than one pass over the characters
    @Benchmark
    public int b08_compareAllTied() {
        return order.compare(tiedA, tiedB);
    }
}
