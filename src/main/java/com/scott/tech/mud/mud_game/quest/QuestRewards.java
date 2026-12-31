package com.scott.tech.mud.mud_game.quest;

import java.util.List;

/**
 * Rewards granted upon quest completion.
 *
 * @param items Item IDs to add to the player's inventory.
 * @param xp Experience points to award.
 * @param gold Gold to award.
 */
public record QuestRewards(
        List<String> items,
        int xp,
        int gold
) {
    public static final QuestRewards NONE = new QuestRewards(List.of(), 0, 0);
    
    public QuestRewards {
        items = items != null ? List.copyOf(items) : List.of();
        gold = Math.max(0, gold);
    }
}
