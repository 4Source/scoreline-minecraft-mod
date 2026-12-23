package io.github.foursource.scoreline.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.github.foursource.scoreline.api.StatAbout.Scope;
import io.github.foursource.scoreline.api.StatAbout.Sort;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.net.payload.StatsRequestPayload;
import io.github.foursource.scoreline.net.payload.StatsResponsePayload;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Game tests of the stats API with Example Mod, a second mod that uses it as a stranger's would: its provider is found, its texts reach each player in their language, and its values are read.
 * <p>
 * The tests know Example Mod only by what a client sees of it, its IDs, texts and command, and use none of its classes.
 */
public final class ApiStatsTests {
    /** The ID of Example Mod's smallest stat. */
    private static final String QUESTS_COMPLETED = "examplemod:quests_completed";
    /** The ID of the stat without a value for a player who never completed a quest. */
    private static final String BALANCE = "examplemod:balance";

    private ApiStatsTests() {}

    /**
     * Lists this group's tests for {@link GameTestRegistration}.
     *
     * @return the tests of this group
     */
    static List<GameTestCase> tests() {
        return List.of(new GameTestCase("t720_hello_in_the_players_language", ApiStatsTests::t720_helloInThePlayersLanguage),
                new GameTestCase("t721_values_of_general_stats", ApiStatsTests::t721_valuesOfGeneralStats),
                new GameTestCase("t722_values_of_stats_about_objects", ApiStatsTests::t722_valuesOfStatsAboutObjects),
                new GameTestCase("t723_language_change_sends_hello_again", ApiStatsTests::t723_languageChangeSendsHelloAgain),
                new GameTestCase("t728_every_way_to_add_a_stat", ApiStatsTests::t728_everyWayToAddAStat));
    }

    // Bug: the provider's registration not found across mods; language files of other languages missing on a server
    private static void t720_helloInThePlayersLanguage(GameTestHelper helper) {
        Map<String, String> nameByLanguage = Map.of("de_de", "Erledigte Quests", "en_us", "Quests Completed");
        nameByLanguage.forEach((language, name) -> {
            HelloPayload hello = onlyHello(helper, MockClient.connect(helper, MockClient.Kind.MODDED, language));

            helper.assertTrue(hello.mods().equals(List.of(new ModName("examplemod", "Example Mod"))), language + ": wrong mods: " + hello.mods());
            helper.assertTrue(hello.descriptions().size() == 16, language + ": expected 16 definitions, got " + hello.descriptions().size());
            assertQuestsName(helper, hello, name);
        });
        helper.succeed();
    }

    // Bug: the value function not reached through the API
    private static void t721_valuesOfGeneralStats(GameTestHelper helper) {
        MockClient client = MockClient.connect(helper, MockClient.Kind.MODDED);
        List<String> stats = List.of(QUESTS_COMPLETED, BALANCE);

        Map<String, Long> before = requestOwnValues(helper, client, stats);
        helper.assertTrue(before.equals(Map.of(QUESTS_COMPLETED, 0L, BALANCE, StatDefinition.NO_VALUE)), "wrong values before the first quest: " + before);

        completeQuest(client);

        Map<String, Long> after = requestOwnValues(helper, client, stats);
        helper.assertTrue(after.equals(Map.of(QUESTS_COMPLETED, 1L, BALANCE, 1250L)), "wrong values after one quest: " + after);
        helper.succeed();
    }

    // Bug: tags empty when the server asks for the definitions; the second definition with the same ID lost
    private static void t722_valuesOfStatsAboutObjects(GameTestHelper helper) {
        MockClient client = MockClient.connect(helper, MockClient.Kind.MODDED);
        completeQuest(client);

        // The sword is no pickaxe, so the server does not know this stat and leaves it out of the answer
        Map<String, Long> values = requestOwnValues(helper, client, List.of("examplemod.times_repaired:minecraft.diamond_pickaxe", "examplemod.times_repaired:minecraft.diamond_sword",
                "examplemod.times_sold:minecraft.bread", "examplemod.times_sold:minecraft.diamond_pickaxe", "examplemod.times_hunted:minecraft.zombie"));

        Map<String, Long> expected = Map.of("examplemod.times_repaired:minecraft.diamond_pickaxe", 1L, "examplemod.times_sold:minecraft.bread", 1L, "examplemod.times_sold:minecraft.diamond_pickaxe",
                1L, "examplemod.times_hunted:minecraft.zombie", 1L);
        helper.assertTrue(values.equals(expected), "wrong values: " + values);
        helper.succeed();
    }

    // Bug: the hello sent again on the event that comes before the new options are stored, so in the old language
    private static void t723_languageChangeSendsHelloAgain(GameTestHelper helper) {
        MockClient client = MockClient.connect(helper, MockClient.Kind.MODDED);
        assertQuestsName(helper, onlyHello(helper, client), "Quests Completed");

        client.changeLanguage("de_de");
        List<HelloPayload> hellos = client.receivedPayloads(HelloPayload.class);
        helper.assertTrue(hellos.size() == 2, "expected one more hello after the language changed, got " + (hellos.size() - 1));
        assertQuestsName(helper, hellos.getLast(), "Erledigte Quests");

        // Another value than now, so the option really changes
        client.changeViewDistance(client.player().clientInformation().viewDistance() + 1);
        int count = client.receivedPayloads(HelloPayload.class).size();
        helper.assertTrue(count == 2, "expected no hello after the view distance changed, got " + (count - 2));
        helper.succeed();
    }

    // Bug: a way to add a stat that no example shows, for example after the API gains one
    private static void t728_everyWayToAddAStat(GameTestHelper helper) {
        List<StatDescription> descriptions = onlyHello(helper, MockClient.connect(helper, MockClient.Kind.MODDED)).descriptions();

        Set<String> targets = new HashSet<>();
        Set<Form> forms = new HashSet<>();
        Set<StatKind> kinds = new HashSet<>();
        Set<String> units = new HashSet<>();
        Map<Identifier, Set<Identifier>> itemsById = new HashMap<>();
        for (StatDescription description : descriptions) {
            forms.add(description.format().form());
            kinds.add(description.kind());
            if (description.format().unit() != null) {
                units.add(String.valueOf(description.format().unit().fallback()));
            }
            StatTarget target = description.target();
            if (target != null) {
                targets.add(target.sort() + " " + target.scope());
                if (target.sort() == Sort.ITEM && target.scope() == Scope.ONE) {
                    itemsById.computeIfAbsent(description.id(), _ -> new HashSet<>()).add(target.id());
                }
            }
        }

        // From the enums' constants, so a new one fails here until Example Mod shows it
        for (Sort sort : Sort.values()) {
            for (Scope scope : Scope.values()) {
                helper.assertTrue(targets.contains(sort + " " + scope), "no stat about " + sort + " " + scope);
            }
        }
        helper.assertTrue(forms.containsAll(Arrays.asList(Form.values())), "not every form is used, only " + forms);
        helper.assertTrue(kinds.containsAll(Arrays.asList(StatKind.values())), "not every kind is used, only " + kinds);
        helper.assertTrue(units.stream().anyMatch(unit -> unit.endsWith("%s")), "no unit before the number, only " + units);
        helper.assertTrue(units.stream().anyMatch(unit -> unit.startsWith("%s")), "no unit after the number, only " + units);
        helper.assertTrue(descriptions.stream().anyMatch(description -> description.target() == null && description.type() != null), "no general stat with a type");
        helper.assertTrue(descriptions.stream().anyMatch(description -> description.target() == null && description.iconItemId() != null), "no general stat with an icon");
        helper.assertTrue(descriptions.stream().anyMatch(description -> description.target() != null && description.target().sort() == Sort.MOB && description.iconItemId() != null),
                "no stat about mobs with an icon");
        helper.assertTrue(itemsById.values().stream().anyMatch(items -> items.size() >= 2), "no ID used for two items");
        helper.succeed();
    }

    /**
     * Completes a quest with Example Mod's command, as if the player had typed it.
     *
     * @param client the player's client
     */
    private static void completeQuest(MockClient client) {
        ServerPlayer player = client.player();
        player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "/examplemod complete_quest");
    }

    /**
     * Gives the one hello a client has received, or fails the test if it has none or several.
     *
     * @param helper the running test's helper
     * @param client the client
     * @return the hello
     */
    private static HelloPayload onlyHello(GameTestHelper helper, MockClient client) {
        List<HelloPayload> hellos = client.receivedPayloads(HelloPayload.class);
        helper.assertTrue(hellos.size() == 1, "expected 1 hello, got " + hellos.size());
        return hellos.getFirst();
    }

    /**
     * Checks in which language a hello names {@value #QUESTS_COMPLETED}; fails the test if the text differs or the stat is missing.
     *
     * @param helper the running test's helper
     * @param hello the hello
     * @param expected the name in the expected language
     */
    private static void assertQuestsName(GameTestHelper helper, HelloPayload hello, String expected) {
        List<StatText> names = new ArrayList<>();
        for (StatDescription description : hello.descriptions()) {
            if (description.id().toString().equals(QUESTS_COMPLETED)) {
                names.add(description.name());
            }
        }
        helper.assertTrue(names.equals(List.of(new StatText("stat.examplemod.quests_completed", expected))), "expected " + QUESTS_COMPLETED + " once as '" + expected + "', got " + names);
    }

    /**
     * Requests stats and gives the client's own values from the answer. Fails the test unless exactly one answer came, with a row for the client's player.
     *
     * @param helper the running test's helper
     * @param client the client that asks
     * @param statIds the stats to ask for
     * @return the player's values by stat ID, only for the stats in the answer
     */
    private static Map<String, Long> requestOwnValues(GameTestHelper helper, MockClient client, List<String> statIds) {
        int earlier = client.receivedPayloads(StatsResponsePayload.class).size();
        client.sendPayload(new StatsRequestPayload(statIds));
        List<StatsResponsePayload> responses = client.receivedPayloads(StatsResponsePayload.class);
        helper.assertTrue(responses.size() == earlier + 1, "expected 1 response, got " + (responses.size() - earlier));

        StatsResponsePayload response = responses.getLast();
        UUID player = client.player().getUUID();
        for (PlayerStats row : response.players()) {
            if (row.player().equals(player)) {
                Map<String, Long> values = new HashMap<>();
                for (int i = 0; i < response.statIds().size(); i++) {
                    values.put(response.statIds().get(i), row.values().get(i));
                }
                return values;
            }
        }
        throw helper.assertionException("no row for " + player);
    }
}
