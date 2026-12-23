package com.example.examplemod;

import java.util.List;
import java.util.UUID;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatFormat;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.api.StatProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The stats Example Mod adds to Scoreline: one for each way the API offers. The only class that uses the API.
 * <p>
 * Scoreline finds it through {@code META-INF/services/io.github.foursource.scoreline.api.StatProvider} and creates it with the constructor without parameters. Without Scoreline nobody loads it.
 */
public final class ExampleStats implements StatProvider {
    /** The namespace of every stat and key: the mod's ID. */
    private static final String NAMESPACE = "examplemod";

    /**
     * Lists the stats, one or two for each way to define one.
     *
     * @return the stats
     */
    @Override
    public List<StatDefinition> statDefinitions() {
        return List.of(
                // The smallest one, here with an icon
                StatDefinition.general(NAMESPACE, "quests_completed", StatKind.COUNTER, (ServerPlayer player) -> PlayerRecords.CURRENT.questsCompleted(player.getUUID())).icon(Items.WRITABLE_BOOK)
                        .build(),
                // Decimals with a unit, and no value for a player the mod knows nothing about
                StatDefinition.general(NAMESPACE, "balance", StatKind.GAUGE, (ServerPlayer player) -> {
                    UUID uuid = player.getUUID();
                    if (PlayerRecords.CURRENT.isKnown(uuid)) {
                        return PlayerRecords.CURRENT.questsCompleted(uuid) * 1250;
                    }
                    return StatDefinition.NO_VALUE;
                }).format(StatFormat.decimals(2).unit("coins")).build(),
                // A unit the English text puts before the number
                StatDefinition.general(NAMESPACE, "fees_paid", StatKind.COUNTER, (ServerPlayer player) -> PlayerRecords.CURRENT.questsCompleted(player.getUUID()) * 3)
                        .format(StatFormat.number().unit("currency")).build(),
                // A time in ticks
                StatDefinition.general(NAMESPACE, "time_on_quests", StatKind.COUNTER, (ServerPlayer player) -> PlayerRecords.CURRENT.questsCompleted(player.getUUID()) * 36000)
                        .format(StatFormat.time()).build(),
                // A distance in centimetres
                StatDefinition.general(NAMESPACE, "distance_on_quests", StatKind.COUNTER, (ServerPlayer player) -> PlayerRecords.CURRENT.questsCompleted(player.getUUID()) * 150000)
                        .format(StatFormat.distance()).build(),
                // A type, for a mod that measures the same of several things: "Wizards: Reputation"
                StatDefinition.general(NAMESPACE, "reputation_wizards", StatKind.GAUGE, (ServerPlayer player) -> PlayerRecords.CURRENT.questsCompleted(player.getUUID()) * 5).type("reputation")
                        .build(),
                // A list the mod knows only at the start: one definition per item, all with the same ID
                StatDefinition
                        .about(StatAbout.item(Items.BREAD), NAMESPACE, "times_sold", StatKind.COUNTER, (ServerPlayer player, Item item) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), item))
                        .build(),
                StatDefinition.about(StatAbout.item(Items.DIAMOND_PICKAXE), NAMESPACE, "times_sold", StatKind.COUNTER,
                        (ServerPlayer player, Item item) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), item)).build(),
                // The items of a tag
                StatDefinition.about(StatAbout.items(ItemTags.PICKAXES), NAMESPACE, "times_repaired", StatKind.COUNTER,
                        (ServerPlayer player, Item item) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), item)).build(),
                // Every item
                StatDefinition
                        .about(StatAbout.everyItem(), NAMESPACE, "times_handed_in", StatKind.COUNTER, (ServerPlayer player, Item item) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), item))
                        .build(),
                // One block
                StatDefinition.about(StatAbout.block(Blocks.BEACON), NAMESPACE, "times_lit", StatKind.COUNTER,
                        (ServerPlayer player, Block block) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), block)).build(),
                // The blocks of a tag
                StatDefinition.about(StatAbout.blocks(BlockTags.LOGS), NAMESPACE, "times_carved", StatKind.COUNTER,
                        (ServerPlayer player, Block block) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), block)).build(),
                // Every block
                StatDefinition.about(StatAbout.everyBlock(), NAMESPACE, "times_inspected", StatKind.COUNTER,
                        (ServerPlayer player, Block block) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), block)).build(),
                // One mob
                StatDefinition.about(StatAbout.mob(EntityTypes.ENDER_DRAGON), NAMESPACE, "times_challenged", StatKind.COUNTER,
                        (ServerPlayer player, EntityType<?> mob) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), mob)).build(),
                // The mobs of a tag
                StatDefinition.about(StatAbout.mobs(EntityTypeTags.UNDEAD), NAMESPACE, "times_banished", StatKind.COUNTER,
                        (ServerPlayer player, EntityType<?> mob) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), mob)).build(),
                // Every mob; one about mobs may have an icon
                StatDefinition.about(StatAbout.everyMob(), NAMESPACE, "times_hunted", StatKind.COUNTER,
                        (ServerPlayer player, EntityType<?> mob) -> PlayerRecords.CURRENT.timesInvolved(player.getUUID(), mob)).icon(Items.BOW).build());
    }
}
