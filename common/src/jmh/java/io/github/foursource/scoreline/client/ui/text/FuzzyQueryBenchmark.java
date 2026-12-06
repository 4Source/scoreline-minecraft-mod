package io.github.foursource.scoreline.client.ui.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * One key press in a search field: the typed text parsed and every stat of the picker ranked by it. A catalog of the picker's size is made up from materials, kinds and stat types, so it needs no game
 * registries.
 */
@State(Scope.Thread)
public class FuzzyQueryBenchmark {
    /** The first part of the made-up object names, such as "Diamond". */
    private static final List<String> MATERIALS = List.of("Oak", "Spruce", "Birch", "Jungle", "Acacia", "Dark Oak", "Mangrove", "Cherry", "Crimson", "Warped", "Stone", "Cobblestone", "Granite",
            "Diorite", "Andesite", "Deepslate", "Iron", "Gold", "Copper", "Diamond", "Emerald", "Lapis", "Redstone", "Netherite", "Coal", "Quartz", "Sandstone", "Red Sandstone", "Prismarine",
            "Blackstone", "White", "Orange", "Magenta", "Light Blue", "Yellow", "Lime", "Pink", "Gray", "Cyan", "Purple");
    /** The second part of the made-up object names, such as "Ore"; 40 materials × 25 kinds give 1,000 objects. */
    private static final List<String> KINDS = List.of("Ore", "Block", "Planks", "Log", "Slab", "Stairs", "Wall", "Fence", "Door", "Trapdoor", "Button", "Pressure Plate", "Sign", "Boat", "Sword",
            "Pickaxe", "Axe", "Shovel", "Hoe", "Helmet", "Chestplate", "Leggings", "Boots", "Bricks", "Carpet");
    /** The stat type IDs; "mined" first, so ties among an object's stats rank "Times Mined" first. */
    private static final List<String> TYPE_IDS = List.of("mined", "crafted", "used", "broken", "picked_up", "dropped", "killed", "killed_by");
    /** The translated names of the stat types, in the order of {@link #TYPE_IDS}. */
    private static final List<String> TYPE_NAMES = List.of("Times Mined", "Times Crafted", "Times Used", "Times Broken", "Picked Up", "Dropped", "Killed", "Killed By");

    /**
     * One stat of the catalog; its fields are built once, as the picker's catalog does.
     *
     * @param name the object's name, such as "Diamond Ore"
     * @param type the stat type's name, such as "Times Mined"
     * @param fields the texts the query is matched against: name, type and ID, folded once here
     */
    record Stat(String name, String type, SearchFields fields) {}

    /** The 8,000 stats, in the picker's order: per object, its stat types. */
    private List<Stat> catalog;

    /** Builds the catalog and checks that both queries find the stat they are typed for. */
    @Setup
    public void setUp() {
        catalog = new ArrayList<>();
        for (String material : MATERIALS) {
            for (String kind : KINDS) {
                String name = material + " " + kind;
                String objectId = name.toLowerCase(Locale.ROOT).replace(' ', '_');
                for (int type = 0; type < TYPE_IDS.size(); type++) {
                    String id = "minecraft." + TYPE_IDS.get(type) + ":minecraft." + objectId;
                    catalog.add(new Stat(name, TYPE_NAMES.get(type), SearchFields.of(List.of(name, TYPE_NAMES.get(type), id))));
                }
            }
        }
        if (catalog.size() != 8_000) {
            throw new IllegalStateException("the catalog has " + catalog.size() + " stats, not 8,000");
        }
        checkFirst("dia ore");
        checkFirst("minecraft mined diamond ore times");
    }

    /**
     * Checks that the query finds the stat a player typing it looks for, so a broken matcher cannot make the benchmark measure an empty result. For "dia ore" all eight Diamond Ore stats tie, and
     * "Times Mined" comes first only because ranking keeps the catalog's order among ties.
     *
     * @param query the typed search
     * @throws IllegalStateException when "Diamond Ore", "Times Mined" is not the first result
     */
    private void checkFirst(String query) {
        List<Stat> ranked = rank(query);
        if (ranked.isEmpty() || !ranked.getFirst().name().equals("Diamond Ore") || !ranked.getFirst().type().equals("Times Mined")) {
            throw new IllegalStateException("\"" + query + "\" does not rank Diamond Ore, Times Mined first: " + (ranked.isEmpty() ? "no result" : ranked.getFirst()));
        }
    }

    /**
     * One key press: parses the query and ranks the catalog by it.
     *
     * @param query the typed search
     * @return the matching stats, best first
     */
    private List<Stat> rank(String query) {
        return FuzzyQuery.rank(catalog, FuzzyQuery.of(query), Stat::fields);
    }

    // B-38: every text folded again with Normalizer and a regex on every call; the dynamic-programming table allocated per text; scores computed again inside the sort's comparator
    /**
     * A short query, as a player types it.
     *
     * @return the ranked stats, so JMH consumes them
     */
    @Benchmark
    public List<Stat> b38_rankCatalog() {
        return rank("dia ore");
    }

    // B-39: the matching cost growing faster than query length × text length, or each word folded again per text
    /**
     * A long query of five words, each tried in all three fields of every stat.
     *
     * @return the ranked stats, so JMH consumes them
     */
    @Benchmark
    public List<Stat> b39_rankLongQuery() {
        return rank("minecraft mined diamond ore times");
    }
}
