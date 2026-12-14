package io.github.foursource.scoreline.api;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class StatAboutTest {
    /** Fills vanilla's registries: without them no item, block or mob has an ID. */
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * Asserts what a stat is about.
     *
     * @param sort the expected sort
     * @param scope the expected scope
     * @param id the expected ID as a string, or null when none is expected
     * @param about what the factory made
     */
    private static void assertAbout(StatAbout.Sort sort, StatAbout.Scope scope, String id, StatAbout<?> about) {
        assertAll(() -> assertEquals(sort, about.sort(), "sort"), () -> assertEquals(scope, about.scope(), "scope"), () -> {
            if (id == null) {
                assertNull(about.id(), "id");
            }
            else {
                assertEquals(Identifier.parse(id), about.id(), "id");
            }
        });
    }

    /**
     * Bug: a block tag sent as an item tag
     */
    @Test
    void t667_everyFactoryKnowsItsSortScopeAndId() {
        assertAll(() -> assertAbout(StatAbout.Sort.ITEM, StatAbout.Scope.ONE, "minecraft:diamond_pickaxe", StatAbout.item(Items.DIAMOND_PICKAXE)),
                () -> assertAbout(StatAbout.Sort.ITEM, StatAbout.Scope.TAG, "minecraft:pickaxes", StatAbout.items(ItemTags.PICKAXES)),
                () -> assertAbout(StatAbout.Sort.ITEM, StatAbout.Scope.EVERY, null, StatAbout.everyItem()),
                () -> assertAbout(StatAbout.Sort.BLOCK, StatAbout.Scope.ONE, "minecraft:diamond_ore", StatAbout.block(Blocks.DIAMOND_ORE)),
                () -> assertAbout(StatAbout.Sort.BLOCK, StatAbout.Scope.TAG, "minecraft:logs", StatAbout.blocks(BlockTags.LOGS)),
                () -> assertAbout(StatAbout.Sort.BLOCK, StatAbout.Scope.EVERY, null, StatAbout.everyBlock()),
                () -> assertAbout(StatAbout.Sort.MOB, StatAbout.Scope.ONE, "minecraft:zombie", StatAbout.mob(EntityTypes.ZOMBIE)),
                () -> assertAbout(StatAbout.Sort.MOB, StatAbout.Scope.TAG, "minecraft:undead", StatAbout.mobs(EntityTypeTags.UNDEAD)),
                () -> assertAbout(StatAbout.Sort.MOB, StatAbout.Scope.EVERY, null, StatAbout.everyMob()));
    }

    /**
     * Bug: a stat about an item that failed to register, which the registry answers with air; a stat about cave air accepted and then never shown
     */
    @Test
    void t667_airIsRefused() {
        assertAll(() -> assertThrows(IllegalArgumentException.class, () -> StatAbout.item(Items.AIR), "item"),
                () -> assertThrows(IllegalArgumentException.class, () -> StatAbout.block(Blocks.AIR), "block: air"),
                () -> assertThrows(IllegalArgumentException.class, () -> StatAbout.block(Blocks.CAVE_AIR), "block: cave air"),
                () -> assertThrows(IllegalArgumentException.class, () -> StatAbout.block(Blocks.VOID_AIR), "block: void air"));
    }
}
