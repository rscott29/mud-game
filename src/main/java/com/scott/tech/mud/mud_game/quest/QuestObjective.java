package com.scott.tech.mud.mud_game.quest;

import java.util.List;

/**
 * A single objective within a quest.
 * Objectives define what the player must do to progress the quest.
 *
 * @param id Unique identifier within this quest.
 * @param type Type of objective determining what action is required.
 * @param description Human-readable description shown in quest log.
 * @param target Target NPC ID (for TALK_TO, DELIVER_ITEM, DEFEND).
 * @param itemId Item ID (for DELIVER_ITEM, COLLECT).
 * @param consumeItem Whether to consume the item when delivered (for DELIVER_ITEM).
 * @param spawnNpcs NPCs to spawn when objective starts (for DEFEND).
 * @param defeatCount Number of spawned enemies to defeat (for DEFEND, DEFEAT).
 * @param failOnTargetDeath Whether quest fails if the defended NPC dies.
 * @param targetHealth Health pool for the defended NPC during DEFEND objectives.
 * @param timeLimitSeconds Time limit for the objective in seconds.
 * @param dialogue Dialogue options for DIALOGUE_CHOICE objectives.
 * @param requiresPrevious Whether this objective requires the previous one to be completed first.
 * @param onComplete Effects to trigger when this objective is completed.
 */
public record QuestObjective(
        String id,
        QuestObjectiveType type,
        String description,
        String target,
        String itemId,
        boolean consumeItem,
        List<String> spawnNpcs,
        int defeatCount,
        boolean failOnTargetDeath,
        int targetHealth,
        int timeLimitSeconds,
        DialogueData dialogue,
        boolean requiresPrevious,
        ObjectiveEffects onComplete
) {
    public QuestObjective {
        spawnNpcs = spawnNpcs != null ? List.copyOf(spawnNpcs) : List.of();
        onComplete = onComplete != null ? onComplete : ObjectiveEffects.NONE;
    }

    public QuestObjective(
            String id,
            QuestObjectiveType type,
            String description,
            String target,
            String itemId,
            boolean consumeItem,
            List<String> spawnNpcs,
            int defeatCount,
            boolean failOnTargetDeath,
            DialogueData dialogue,
            boolean requiresPrevious,
            ObjectiveEffects onComplete
    ) {
        this(id, type, description, target, itemId, consumeItem, spawnNpcs, defeatCount,
                failOnTargetDeath, 0, 0, dialogue, requiresPrevious, onComplete);
    }
    
    /**
     * Dialogue tree data for DIALOGUE_CHOICE objectives.
     */
    public record DialogueData(
            String question,
            List<DialogueChoice> choices,
            DialogueData followUp
    ) {
        public DialogueData {
            choices = choices != null ? List.copyOf(choices) : List.of();
        }
    }
    
    /**
     * A single dialogue choice option.
     */
    public record DialogueChoice(
            String text,
            boolean correct,
            String response
    ) {}
}
