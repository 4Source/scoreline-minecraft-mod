package io.github.foursource.scoreline.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.platform.NeoForgeGameServer;
import io.github.foursource.scoreline.server.ServerStat;
import io.github.foursource.scoreline.server.ServerStats;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Game tests of stats about a mob that a mod adds. NeoForge keeps such a mob's attributes, by which Scoreline tells mobs from arrows and boats, apart from Minecraft's own; the unit tests run without
 * NeoForge and cannot register one.
 * <p>
 * The mob exists only in the game-test server: on the servers of the other runs, a client without it could not join.
 */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class ModMobTests {
    /** The mob's ID. */
    private static final ResourceKey<EntityType<?>> MOB_ID = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("testmod", "gem_golem"));
    /** The mob, made by {@link #registerMob}. */
    private static EntityType<Zombie> mob;

    private ModMobTests() {}

    /**
     * Registers the mob, as a mod does.
     *
     * @param event the registration event on the mod bus, fired once per registry
     */
    @SubscribeEvent
    public static void registerMob(RegisterEvent event) {
        if (ServerModLoader.isGameTestServer()) {
            event.register(Registries.ENTITY_TYPE, MOB_ID.identifier(), () -> {
                mob = EntityType.Builder.<Zombie>of(Zombie::new, MobCategory.MONSTER).build(MOB_ID);
                return mob;
            });
        }
    }

    /**
     * Gives the mob its attributes, as a mod does.
     *
     * @param event the event on the mod bus that asks for them
     */
    @SubscribeEvent
    public static void createAttributes(EntityAttributeCreationEvent event) {
        if (ServerModLoader.isGameTestServer()) {
            event.put(mob, Zombie.createAttributes().build());
        }
    }

    /**
     * Lists this group's tests for {@link GameTestRegistration}.
     *
     * @return the tests of this group
     */
    static List<GameTestCase> tests() {
        return List.of(new GameTestCase("t727_stat_about_a_mods_mob", ModMobTests::t727_statAboutAModsMob));
    }

    // Bug: only Minecraft's own mobs recognized as mobs, so a mod's stat about its own boss is never found
    private static void t727_statAboutAModsMob(GameTestHelper helper) {
        ServerPlayer player = MockClient.connect(helper, MockClient.Kind.MODDED).player();

        for (StatAbout<EntityType<?>> about : List.of(StatAbout.mob(mob), StatAbout.everyMob())) {
            List<String> warnings = new ArrayList<>();
            StatDefinition fought = StatDefinition.about(about, Identifier.parse("testmod:fought"), "stat.fought", StatKind.COUNTER, (_, type) -> type == mob ? 7 : 8).build();
            ServerStats<ServerPlayer> stats = new ServerStats<>(new NeoForgeGameServer(helper.getLevel().getServer()), List.of(fought), (message, _) -> warnings.add(message), () -> 0);

            Optional<ServerStat<ServerPlayer>> stat = stats.find("testmod.fought:testmod.gem_golem");
            helper.assertTrue(stat.isPresent(), "the mob's stat was not found, about " + about.scope());
            List<List<Long>> rows = List.of(new ArrayList<>());
            stat.orElseThrow().appendValues(List.of(player), rows);
            helper.assertTrue(rows.equals(List.of(List.of(7L))), "wrong value: " + rows);
            helper.assertTrue(warnings.isEmpty(), "unexpected warnings: " + warnings);
            helper.assertTrue(stats.find("testmod.fought:minecraft." + EntityType.getKey(EntityTypes.ARROW).getPath()).isEmpty(), "an arrow is no mob");
        }
        helper.succeed();
    }
}
