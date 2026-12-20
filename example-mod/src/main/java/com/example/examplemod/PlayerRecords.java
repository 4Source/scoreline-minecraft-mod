package com.example.examplemod;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * What Example Mod remembers about each player: how many quests they completed. In memory only, so the example stays short; a real mod would save it.
 * <p>
 * Every quest is the same: hand in bread and a diamond pickaxe, find an oak log and a beacon, beat a zombie and the ender dragon. All other values follow from the number of quests. Used on the server
 * thread only.
 */
public final class PlayerRecords {
    /** The records of the running server. A constant, because Java creates {@link ExampleStats} itself and cannot pass it anything. */
    public static final PlayerRecords CURRENT = new PlayerRecords();

    /** What every quest involves: the items handed in, the blocks found and the mobs beaten. */
    private static final Set<Object> INVOLVED = Set.of(Items.BREAD, Items.DIAMOND_PICKAXE, Blocks.OAK_LOG, Blocks.BEACON, EntityTypes.ZOMBIE, EntityTypes.ENDER_DRAGON);

    /** The number of completed quests by the player's UUID. A player without an entry never completed one. */
    private final Map<UUID, Long> questsByPlayer = new HashMap<>();

    /**
     * Counts one more quest.
     *
     * @param player the player's UUID
     */
    public void completeQuest(UUID player) {
        long value = questsByPlayer.getOrDefault(player, 0L);
        value++;
        questsByPlayer.put(player, value);
    }

    /**
     * Tells whether a player ever completed a quest.
     *
     * @param player the player's UUID
     * @return true from the first quest on
     */
    public boolean isKnown(UUID player) {
        return questsByPlayer.containsKey(player);
    }

    /**
     * Counts a player's quests.
     *
     * @param player the player's UUID
     * @return the number; 0 for an unknown player
     */
    public long questsCompleted(UUID player) {
        return questsByPlayer.getOrDefault(player, 0L);
    }

    /**
     * Counts how often an item, block or mob had a part in a player's quests.
     *
     * @param player the player's UUID
     * @param object the item, block or entity type
     * @return the number of quests for one the quest names, otherwise 0
     */
    public long timesInvolved(UUID player, Object object) {
        if (INVOLVED.contains(object)) {
            return questsCompleted(player);
        }
        else {
            return 0;
        }
    }

    /** Forgets every player, so the next singleplayer world does not start with the records of the last one. */
    public void clear() {
        questsByPlayer.clear();
    }
}
