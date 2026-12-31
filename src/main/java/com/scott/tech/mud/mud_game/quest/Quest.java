package com.scott.tech.mud.mud_game.quest;

import java.util.List;

/**
 * A complete quest definition loaded from quests.json.
 * Quests define a series of objectives the player must complete for rewards.
 *
 * @param id Unique quest identifier.
 * @param name Display name shown to the player.
 * @param description Summary description shown in quest log.
 * @param giver ID of the NPC or notice board that offers this quest.
 * @param startDialogue Dialogue lines shown when the quest is offered/accepted.
 * @param prerequisites Requirements to accept this quest.
 * @param recommendedLevel Suggested player level for a fair attempt.
 * @param challengeRating Broad difficulty signal shown in quest UI.
 * @param objectives Ordered list of objectives to complete.
 * @param rewards Rewards granted on completion.
 * @param completionDialogue Dialogue lines shown when the quest is completed.
 * @param completionEffects Special effects triggered on completion.
 * @param daily May be completed once per character per UTC day.
 */
public record Quest(
        String id,
        String name,
        String description,
        String giver,
        List<String> startDialogue,
        QuestPrerequisites prerequisites,
        int recommendedLevel,
        QuestChallengeRating challengeRating,
        List<QuestObjective> objectives,
        QuestRewards rewards,
        List<String> completionDialogue,
        QuestCompletionEffects completionEffects,
        boolean daily
) {
    public Quest {
        startDialogue = startDialogue != null ? List.copyOf(startDialogue) : List.of();
        prerequisites = prerequisites != null ? prerequisites : QuestPrerequisites.NONE;
        recommendedLevel = Math.max(1, recommendedLevel > 0 ? recommendedLevel : prerequisites.minLevel());
        challengeRating = challengeRating != null
                ? challengeRating
                : QuestChallengeRating.forRecommendedLevel(recommendedLevel);
        objectives = objectives != null ? List.copyOf(objectives) : List.of();
        rewards = rewards != null ? rewards : QuestRewards.NONE;
        completionDialogue = completionDialogue != null ? List.copyOf(completionDialogue) : List.of();
        completionEffects = completionEffects != null ? completionEffects : QuestCompletionEffects.NONE;
    }

    public Quest(String id, String name, String description, String giver,
                 List<String> startDialogue, QuestPrerequisites prerequisites,
                 int recommendedLevel, QuestChallengeRating challengeRating,
                 List<QuestObjective> objectives, QuestRewards rewards,
                 List<String> completionDialogue, QuestCompletionEffects completionEffects) {
        this(id, name, description, giver, startDialogue, prerequisites, recommendedLevel,
                challengeRating, objectives, rewards, completionDialogue, completionEffects, false);
    }

    public Quest(
            String id,
            String name,
            String description,
            String giver,
            List<String> startDialogue,
            QuestPrerequisites prerequisites,
            List<QuestObjective> objectives,
            QuestRewards rewards,
            List<String> completionDialogue,
            QuestCompletionEffects completionEffects
    ) {
        this(id,
                name,
                description,
                giver,
                startDialogue,
                prerequisites,
                prerequisites != null ? prerequisites.minLevel() : 1,
                null,
                objectives,
                rewards,
                completionDialogue,
                completionEffects);
    }
    
    /**
     * Returns the first objective, if any.
     */
    public QuestObjective getFirstObjective() {
        return objectives.isEmpty() ? null : objectives.get(0);
    }
    
    /**
     * Returns the objective following the given one, or null if it's the last.
     */
    public QuestObjective getNextObjective(String currentObjectiveId) {
        for (int i = 0; i < objectives.size() - 1; i++) {
            if (objectives.get(i).id().equals(currentObjectiveId)) {
                return objectives.get(i + 1);
            }
        }
        return null;
    }
    
    /**
     * Returns an objective by its ID.
     */
    public QuestObjective getObjective(String objectiveId) {
        return objectives.stream()
                .filter(o -> o.id().equals(objectiveId))
                .findFirst()
                .orElse(null);
    }
}
