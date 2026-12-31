package com.scott.tech.mud.mud_game.quest;

import com.scott.tech.mud.mud_game.model.Direction;

import java.util.List;

/**
 * Side effects triggered when a quest objective is completed.
 *
 * @param relocateItem Item to relocate to a random room after objective completes.
 * @param encounter Runtime encounter to trigger immediately after the objective completes.
 * @param startFollowing NPC ID to start following the player.
 * @param stopFollowing NPC ID to stop following the player.
 * @param addItems Items to add to player inventory when objective completes.
 * @param dialogue Dialogue lines to show when this effect triggers.
 */
public record ObjectiveEffects(
        RelocateItem relocateItem,
        Encounter encounter,
        String startFollowing,
        String stopFollowing,
        List<String> addItems,
        List<String> dialogue
) {
    public static final ObjectiveEffects NONE = new ObjectiveEffects(null, null, null, null, List.of(), List.of());
    
    public ObjectiveEffects {
        addItems = addItems != null ? List.copyOf(addItems) : List.of();
        dialogue = dialogue != null ? List.copyOf(dialogue) : List.of();
    }

    /**
     * Defines a spawned encounter that can temporarily lock room exits.
     *
     * @param spawnNpcs NPC template IDs to spawn as runtime instances in the current room.
     * @param blockExits Exits to lock until the spawned enemies are defeated.
     */
    public record Encounter(
            List<String> spawnNpcs,
            List<Direction> blockExits
    ) {
        public Encounter {
            spawnNpcs = spawnNpcs != null ? List.copyOf(spawnNpcs) : List.of();
            blockExits = blockExits != null ? List.copyOf(blockExits) : List.of();
        }
    }
    
    /**
     * Defines an item to relocate to a random room.
     *
     * @param itemId The item ID to relocate.
     * @param targetRooms List of possible room IDs where the item can appear.
     * @param description Optional description for the relocated instance.
     */
    public record RelocateItem(
            String itemId,
            List<String> targetRooms,
            String description
    ) {
        public RelocateItem {
            targetRooms = targetRooms != null ? List.copyOf(targetRooms) : List.of();
        }
    }
}
