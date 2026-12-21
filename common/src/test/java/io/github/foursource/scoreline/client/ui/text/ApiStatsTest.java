package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

public class ApiStatsTest {
    /** The type of the earlier description about the diamond. */
    private static final StatText SOLD_ONE = new StatText("stat_type.shopmod.sold", "Sold (one)");
    /** The type of the later description about every item. */
    private static final StatText SOLD_EVERY = new StatText("stat_type.shopmod.sold", "Sold (every)");
    /** A general stat whose ID looks like that of the bow's stat of the description about every item. */
    private static final String BOW_SOLD = "shopmod.sold:minecraft.bow";

    /** Fills vanilla's registries, which the objects of the stats live in; takes several seconds, once per JVM. */
    @BeforeAll
    static void loadRegistries() {
        GameRegistries.load();
    }

    /**
     * Makes the description of a general stat.
     *
     * @param id the stat's ID
     * @return the description, with a name alone
     */
    private static StatDescription general(String id) {
        return new StatDescription(Identifier.parse(id), StatKind.COUNTER, new StatText("stat." + id.replace(':', '.'), id), null, ValueFormat.of(Form.NUMBER), null, null);
    }

    /**
     * Makes the description of a stat about items.
     *
     * @param id the description's ID
     * @param about which items
     * @param type its type, which tells two descriptions with the same ID apart
     * @return the description, without an icon
     */
    private static StatDescription about(String id, StatAbout<?> about, StatText type) {
        return new StatDescription(Identifier.parse(id), StatKind.COUNTER, null, type, ValueFormat.of(Form.NUMBER), StatTarget.of(about), null);
    }

    /**
     * Bug: the picker offering another stat than the column then shows, because the lists and {@code find} decide differently which description an ID belongs to; a stat listed twice, also when a
     * server sends a general stat's ID twice
     */
    @Test
    void t730_listsAndFindAgree() {
        // A modified server may send a general stat's ID twice; the later one has another name, so the test sees which one answers
        StatDescription balanceAgain = new StatDescription(Identifier.parse("examplemod:balance"), StatKind.GAUGE, new StatText("stat.examplemod.balance", "Kontostand"), null,
                ValueFormat.of(Form.NUMBER), null, null);
        // The general stat with the bow's ID comes after those about items, so it wins by being general, not by its place
        ApiStats stats = new ApiStats(List.of(general("examplemod:quests_completed"), general("examplemod:balance"), about("shopmod:sold", StatAbout.item(Items.DIAMOND), SOLD_ONE),
                about("shopmod:sold", StatAbout.everyItem(), SOLD_EVERY), general(BOW_SOLD), balanceAgain));
        List<List<StatColumn>> lists = List.of(stats.generalStats(), stats.objectStats(), stats.mobStats());

        List<String> statIds = new ArrayList<>();
        for (List<StatColumn> list : lists) {
            for (StatColumn column : list) {
                assertEquals(Optional.of(column), stats.find(column.statId()), "find gives the listed column of " + column.statId());
                statIds.add(column.statId());
            }
        }
        Set<String> distinct = new HashSet<>(statIds);

        assertAll(() -> assertEquals(statIds.size(), distinct.size(), "no ID listed twice"),
                () -> assertEquals(List.of("examplemod:quests_completed", "examplemod:balance", BOW_SOLD), stats.generalStats().stream().map(StatColumn::statId).toList(), "general"),
                () -> assertEquals(Optional.of("examplemod:balance"), stats.find("examplemod:balance").map(column -> column.name().fallback()), "the earlier general one wins"),
                () -> assertEquals(Optional.of(SOLD_ONE), stats.find("shopmod.sold:minecraft.diamond").map(StatColumn::type), "the earlier description wins"),
                () -> assertEquals(Optional.of(SOLD_EVERY), stats.find("shopmod.sold:minecraft.emerald").map(StatColumn::type), "the later one has the other items"),
                () -> assertNull(stats.find(BOW_SOLD).orElseThrow().type(), "the general stat wins"),
                () -> assertFalse(stats.objectStats().stream().anyMatch(column -> column.statId().equals(BOW_SOLD)), "the bow's stat hidden"),
                () -> assertEquals(List.of(), stats.mobStats(), "no mobs"), () -> assertEquals(Optional.empty(), stats.find("shopmod.sold:minecraft.air"), "air"),
                () -> assertEquals(Optional.empty(), stats.find("examplemod:gone"), "an ID the server lacks"));
    }
}
