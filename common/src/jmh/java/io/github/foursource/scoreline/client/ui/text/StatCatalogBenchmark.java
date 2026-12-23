package io.github.foursource.scoreline.client.ui.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import io.github.foursource.scoreline.server.ServerSettings;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

/**
 * What the stats of a server cost the client when they arrive and when one of them is first shown: the largest hello there may be, half of its stats general and half about every item. Neither runs
 * per frame, but a join must not stall on 1,500 items times 500 descriptions.
 */
public class StatCatalogBenchmark {
    /** The six stats looked up per round: one item each of the last descriptions about every item, which a search from the front reaches last. */
    private static final List<String> SHOWN_STAT_IDS = List.of("benchmod.sold_999:minecraft.diamond_sword", "benchmod.sold_997:minecraft.bow", "benchmod.sold_995:minecraft.stone",
            "benchmod.sold_993:minecraft.oak_log", "benchmod.sold_991:minecraft.bread", "benchmod.sold_989:minecraft.emerald");

    /** The catalog as the game client holds it, and the largest hello there may be. */
    abstract static class Catalog {
        /** The catalog under test; it fails on any warning, as every ID looked up is the server's. */
        StatCatalog catalog;
        /** {@link Protocol#MAX_DEFINITIONS} descriptions, every second one about every item. */
        HelloPayload hello;

        /** Makes the hello and a catalog without a server's stats. */
        void setUpCatalog() {
            // The catalog reads the items from vanilla's registries, which the bootstrap fills
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            List<StatDescription> descriptions = new ArrayList<>(Protocol.MAX_DEFINITIONS);
            for (int i = 0; i < Protocol.MAX_DEFINITIONS; i++) {
                descriptions.add(i % 2 == 0 ? general("benchmod:stat_" + i) : aboutEveryItem("benchmod:sold_" + i));
            }
            hello = new HelloPayload(Protocol.VERSION, ServerSettings.REFRESH_INTERVAL.defaultValue(), List.of(), descriptions);
            catalog = new StatCatalog(warning -> {
                throw new IllegalStateException("unexpected catalog warning: " + warning);
            }, () -> {
                // No view to tell
            }, id -> Optional.empty());
        }

        /** Fails unless the catalog finds the six stats. */
        void checkShownStatsFound() {
            for (String statId : SHOWN_STAT_IDS) {
                Optional<StatColumn> column = catalog.lookUp(statId);
                if (column.isEmpty() || !column.get().type().key().equals("stat_type.benchmod.sold")) {
                    throw new IllegalStateException("the server's stat should be found: " + statId);
                }
            }
        }
    }

    /** B-46: the catalog before the player joins. */
    @State(Scope.Thread)
    public static class BeforeJoin extends Catalog {
        /** Makes the catalog, checks once that the hello makes the stats findable, and leaves the server again. */
        @Setup
        public void setUp() {
            setUpCatalog();
            // The hello must make the stats findable, or the benchmark measures nothing
            catalog.onHello(hello);
            checkShownStatsFound();
            catalog.onServerLeft();
        }
    }

    /** B-51: the catalog after the hello. */
    @State(Scope.Thread)
    public static class Joined extends Catalog {
        /** Makes the catalog, joins with the hello and checks that the stats are found. */
        @Setup
        public void setUp() {
            setUpCatalog();
            catalog.onHello(hello);
            checkShownStatsFound();
        }
    }

    /**
     * Makes the description of a general stat.
     *
     * @param id its ID
     * @return the description, with a name and a fallback
     */
    private static StatDescription general(String id) {
        return new StatDescription(Identifier.parse(id), StatKind.COUNTER, new StatText("stat." + id.replace(':', '.'), "A stat"), null, ValueFormat.of(Form.NUMBER), null, null);
    }

    /**
     * Makes the description of a stat about every item.
     *
     * @param id its ID
     * @return the description, with a type and a fallback
     */
    private static StatDescription aboutEveryItem(String id) {
        return new StatDescription(Identifier.parse(id), StatKind.COUNTER, null, new StatText("stat_type.benchmod.sold", "Sold"), ValueFormat.of(Form.NUMBER), StatTarget.of(StatAbout.everyItem()),
                null);
    }

    // B-46: the members of a tag or of every item listed when the hello arrives, although only an open picker needs them
    @Benchmark
    public StatCatalog b46_helloThenLeave(BeforeJoin state) {
        state.catalog.onHello(state.hello);
        state.catalog.onServerLeft();
        return state.catalog;
    }

    // B-51: all items listed to find one, or the descriptions before the matching one each asked for their members
    @Benchmark
    public void b51_lookUpAfterTagsUpdated(Joined state, Blackhole blackhole) {
        // Drops the results kept from the round before, as a /reload does
        state.catalog.onTagsUpdated();
        for (String statId : SHOWN_STAT_IDS) {
            blackhole.consume(state.catalog.lookUp(statId));
        }
    }
}
