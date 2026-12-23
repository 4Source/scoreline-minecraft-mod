package io.github.foursource.scoreline.server;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.Protocol;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** What other mods' stat definitions cost when a server starts. */
@State(Scope.Thread)
public class ServerStatsBenchmark {
    /** The most definitions there may be, each about one item and all with the same ID, as a shop with a price list makes them. */
    private List<StatDefinition> sameId;
    /** The most definitions there may be, each about every item and with an ID of its own. */
    private List<StatDefinition> ownIds;

    /** Makes the definitions, and fails unless all of them stay without a warning. */
    @Setup
    public void setUp() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        sameId = BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR).limit(Protocol.MAX_DEFINITIONS).map(item -> definition("shopmod:sold", StatAbout.item(item))).toList();
        ownIds = IntStream.range(0, Protocol.MAX_DEFINITIONS).mapToObj(i -> definition("shopmod:sold_" + i, StatAbout.everyItem())).toList();
        if (b49_takeOneIdForManyItems().definitions().size() != Protocol.MAX_DEFINITIONS || b50_takeManyIdsForEveryItem().definitions().size() != Protocol.MAX_DEFINITIONS) {
            throw new IllegalStateException("every definition should stay");
        }
    }

    /**
     * Makes a definition whose values nobody reads.
     *
     * @param id its ID
     * @param about what it is about
     * @return the definition
     */
    private static StatDefinition definition(String id, StatAbout<Item> about) {
        return StatDefinition.about(about, Identifier.parse(id), "stat.sold", StatKind.COUNTER, (player, item) -> 0).build();
    }

    /**
     * Takes definitions as a starting server does. A warning fails the benchmark.
     *
     * @param definitions the definitions of all mods
     * @return the lookup made of them
     */
    private static ServerStats<UUID> take(List<StatDefinition> definitions) {
        return new ServerStats<>(new BenchmarkGameServer(new ArrayList<>()), definitions, (message, error) -> {
            throw new IllegalStateException("unexpected warning: " + message);
        }, System::nanoTime);
    }

    // B-49: each definition compared with every earlier one by going through all items, so the start of a server takes longer with the square of the definitions
    @Benchmark
    public ServerStats<UUID> b49_takeOneIdForManyItems() {
        return take(sameId);
    }

    // B-50: all items listed for a definition that no earlier one can share a stat with
    @Benchmark
    public ServerStats<UUID> b50_takeManyIdsForEveryItem() {
        return take(ownIds);
    }
}
