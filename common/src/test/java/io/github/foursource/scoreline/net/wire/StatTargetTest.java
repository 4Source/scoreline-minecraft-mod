package io.github.foursource.scoreline.net.wire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.RegistryTags;
import io.github.foursource.scoreline.api.StatAbout;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class StatTargetTest {
    /** An ID nothing has, as of a mod the other side lacks. */
    private static final Identifier UNKNOWN = Identifier.parse("testmod:gone");

    /** Fills vanilla's registries: without them there is no item, block or mob. */
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * Copies a registry's entries, without some of them.
     *
     * @param registry the registry
     * @param without the entries to leave out
     * @return the other entries, in registry order
     */
    private static List<Object> entriesWithout(Registry<?> registry, Object... without) {
        List<Object> entries = new ArrayList<>();
        registry.forEach(entries::add);
        entries.removeAll(List.of(without));
        return entries;
    }

    /**
     * Asserts which objects a target includes, and that it finds each of them by its name.
     *
     * @param expected the objects, in order
     * @param target the target
     */
    private static void assertMembers(List<?> expected, StatTarget target) {
        List<Object> members = target.members();
        assertEquals(expected, members, () -> "members of " + target);
        for (Object member : members) {
            assertEquals(Optional.of(member), target.find(StatTarget.nameOf(member)), () -> StatTarget.nameOf(member) + " in " + target);
        }
    }

    /**
     * Asserts that a target finds nothing by some names.
     *
     * @param target the target
     * @param names the names
     */
    private static void assertFindsNone(StatTarget target, String... names) {
        for (String name : names) {
            assertEquals(Optional.empty(), target.find(name), () -> "'" + name + "' in " + target);
        }
    }

    /**
     * Bug: the name built otherwise than Minecraft builds it, so a stat's ID differs from the one in the docs
     */
    @Test
    void t672_nameIsTheOneOfMinecraftsStatIds() {
        assertEquals("minecraft.diamond_sword", StatTarget.nameOf(Items.DIAMOND_SWORD));
        assertEquals("minecraft.diamond_ore", StatTarget.nameOf(Blocks.DIAMOND_ORE));
        assertEquals("minecraft.zombie", StatTarget.nameOf(EntityTypes.ZOMBIE));
    }

    /**
     * Bug: the sort, the scope or the ID lost on the way from the API
     */
    @Test
    void t672_targetKeepsWhatTheStatIsAbout() {
        assertEquals(new StatTarget(StatAbout.Sort.BLOCK, StatAbout.Scope.ONE, Identifier.parse("minecraft:diamond_ore")), StatTarget.of(StatAbout.block(Blocks.DIAMOND_ORE)));
        assertEquals(new StatTarget(StatAbout.Sort.ITEM, StatAbout.Scope.TAG, Identifier.parse("minecraft:pickaxes")), StatTarget.of(StatAbout.items(ItemTags.PICKAXES)));
        assertEquals(new StatTarget(StatAbout.Sort.MOB, StatAbout.Scope.EVERY, null), StatTarget.of(StatAbout.everyMob()));
    }

    /**
     * Bug: the picker offering a stat about air or an arrow, which the server refuses, or leaving out the player
     */
    @Test
    void t672_everyObject() {
        StatTarget everyItem = StatTarget.of(StatAbout.everyItem());
        assertMembers(entriesWithout(BuiltInRegistries.ITEM, Items.AIR), everyItem);
        assertFindsNone(everyItem, "minecraft.air");

        StatTarget everyBlock = StatTarget.of(StatAbout.everyBlock());
        assertMembers(entriesWithout(BuiltInRegistries.BLOCK, Blocks.AIR, Blocks.CAVE_AIR, Blocks.VOID_AIR), everyBlock);
        assertFindsNone(everyBlock, "minecraft.air", "minecraft.cave_air", "minecraft.void_air");

        StatTarget everyMob = StatTarget.of(StatAbout.everyMob());
        List<Object> mobs = everyMob.members();
        assertTrue(mobs.containsAll(List.of(EntityTypes.ZOMBIE, EntityTypes.PLAYER)), () -> "mobs: " + mobs);
        assertFalse(mobs.contains(EntityTypes.ARROW), "an arrow");
        assertFalse(mobs.contains(EntityTypes.OAK_BOAT), "a boat");
        // The same mobs picked from the registry: each is there once and in registry order
        assertMembers(entriesWithout(BuiltInRegistries.ENTITY_TYPE).stream().filter(mobs::contains).toList(), everyMob);
        assertFindsNone(everyMob, "minecraft.arrow", "minecraft.oak_boat");
    }

    /**
     * Bug: a stat about one object offered for others, or for what the registry gives in place of an unknown item or block: air
     */
    @Test
    void t672_oneObject() {
        StatTarget zombie = StatTarget.of(StatAbout.mob(EntityTypes.ZOMBIE));
        assertMembers(List.of(EntityTypes.ZOMBIE), zombie);
        assertFindsNone(zombie, "minecraft.skeleton");
        StatTarget bow = StatTarget.of(StatAbout.item(Items.BOW));
        assertMembers(List.of(Items.BOW), bow);
        assertFindsNone(bow, "minecraft.diamond_sword");
        StatTarget stone = StatTarget.of(StatAbout.block(Blocks.STONE));
        assertMembers(List.of(Blocks.STONE), stone);
        assertFindsNone(stone, "minecraft.dirt");

        // The API does not refuse an arrow
        assertMembers(List.of(), StatTarget.of(StatAbout.mob(EntityTypes.ARROW)));
        for (StatAbout.Sort sort : StatAbout.Sort.values()) {
            StatTarget unknown = new StatTarget(sort, StatAbout.Scope.ONE, UNKNOWN);
            assertMembers(List.of(), unknown);
            // The last two are what the registries give for an unknown ID
            assertFindsNone(unknown, "testmod.gone", "minecraft.air", "minecraft.pig");
        }
    }

    /**
     * Bug: a tag listed in its file's order or with the air and arrows in it; an unknown tag throwing or taken for every object
     */
    @Test
    void t672_tag() {
        // Filled against the registry's order
        try (RegistryTags<?> items = RegistryTags.of(BuiltInRegistries.ITEM).fill(ItemTags.PICKAXES, Items.DIAMOND_PICKAXE, Items.AIR, Items.WOODEN_PICKAXE);
                RegistryTags<?> blocks = RegistryTags.of(BuiltInRegistries.BLOCK).fill(BlockTags.LOGS, Blocks.SPRUCE_LOG, Blocks.CAVE_AIR, Blocks.OAK_LOG);
                RegistryTags<?> mobs = RegistryTags.of(BuiltInRegistries.ENTITY_TYPE).fill(EntityTypeTags.UNDEAD, EntityTypes.ZOMBIE, EntityTypes.ARROW, EntityTypes.SKELETON)) {
            StatTarget pickaxes = StatTarget.of(StatAbout.items(ItemTags.PICKAXES));
            assertMembers(List.of(Items.WOODEN_PICKAXE, Items.DIAMOND_PICKAXE), pickaxes);
            assertFindsNone(pickaxes, "minecraft.air", "minecraft.diamond_sword");
            StatTarget logs = StatTarget.of(StatAbout.blocks(BlockTags.LOGS));
            assertMembers(List.of(Blocks.OAK_LOG, Blocks.SPRUCE_LOG), logs);
            assertFindsNone(logs, "minecraft.cave_air", "minecraft.stone");
            StatTarget undead = StatTarget.of(StatAbout.mobs(EntityTypeTags.UNDEAD));
            assertMembers(List.of(EntityTypes.SKELETON, EntityTypes.ZOMBIE), undead);
            assertFindsNone(undead, "minecraft.arrow", "minecraft.pig");

            StatTarget unknown = StatTarget.of(StatAbout.items(TagKey.create(Registries.ITEM, UNKNOWN)));
            assertMembers(List.of(), unknown);
            assertFindsNone(unknown, "minecraft.diamond_pickaxe");
        }
    }

    /**
     * Bug: a name from a client's request throwing on the server thread, or found although the client files the stat under another name
     */
    @Test
    void t672_findsOnlyTheNameMinecraftGives() {
        for (StatAbout<?> about : List.of(StatAbout.everyItem(), StatAbout.everyBlock(), StatAbout.everyMob())) {
            assertFindsNone(StatTarget.of(about), "", ".", "minecraft", "minecraft.", "minecraft.no_such_thing", "testmod.gone");
        }
        assertFindsNone(StatTarget.of(StatAbout.everyItem()), "diamond_sword", ".diamond_sword", "minecraft:diamond_sword", "Minecraft.diamond_sword", "minecraft.Diamond_sword",
                "minecraft/x.diamond_sword");
    }

    /**
     * Bug: an empty target written as if it were one, so the description's flags announce a target that is not there
     */
    @Test
    void t683_refusesToEncodeAnEmptyTarget() {
        assertThrows(IllegalArgumentException.class, () -> StatTarget.STREAM_CODEC.encode(Unpooled.buffer(), Optional.empty()));
    }
}
