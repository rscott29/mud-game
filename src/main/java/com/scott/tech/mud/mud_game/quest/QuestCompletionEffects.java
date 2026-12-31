package com.scott.tech.mud.mud_game.quest;

import com.scott.tech.mud.mud_game.model.Direction;

import java.util.List;

/**
 * Side effects triggered when a quest is completed.
 *
 * @param revealHiddenExit Hidden exit to reveal on completion.
 * @param npcDescriptionUpdates NPC description updates on completion.
 * @param resetDiscoveredExits Discovered exits to remove when the quest is reset.
 */
public record QuestCompletionEffects(
        HiddenExitReveal revealHiddenExit,
        List<NpcDescriptionUpdate> npcDescriptionUpdates,
        List<HiddenExitReveal> resetDiscoveredExits
) {
    public static final QuestCompletionEffects NONE = new QuestCompletionEffects(null, List.of(), List.of());
    
    /**
     * Defines a hidden exit to reveal.
     */
    public record HiddenExitReveal(
            String roomId,
            Direction direction
    ) {}

    /**
     * Defines an NPC description update.
     */
    public record NpcDescriptionUpdate(
            String npcId,
            String newDescription,
            String originalDescription
    ) {}
}
