package com.scott.tech.mud.mud_game.world;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scott.tech.mud.mud_game.config.WorldFiles;
import com.scott.tech.mud.mud_game.exception.WorldLoadException;
import com.scott.tech.mud.mud_game.model.Npc;
import com.scott.tech.mud.mud_game.model.Reputation;
import com.scott.tech.mud.mud_game.model.Room;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Optional, immutable content for the shared defense scheduler and reputation rules. */
public record WorldActivities(int initialDelaySeconds, List<Defense> defenses, Reputation reputation) {
    public static final WorldActivities EMPTY = new WorldActivities(0, List.of(), null);

    public WorldActivities {
        defenses = defenses == null ? List.of() : List.copyOf(defenses);
    }

    public record Rewards(int xp, int gold, int reputation) {}

    public record Defense(String name, String roomId, String enemyId, String attackKeyword,
                          int enemyCount, int capacity, int durationSeconds, int warningSeconds,
                          int cooldownSeconds, Rewards rewards, String call, String directions,
                          String warning, String victory, String failure) {}

    static WorldActivities load(ObjectMapper mapper, Map<String, Room> rooms, Map<String, Npc> npcs)
            throws IOException {
        var file = WorldFiles.resource("world/activities.json");
        if (!file.exists()) return EMPTY;
        try (InputStream input = file.getInputStream()) {
            WorldActivities activities = mapper.readValue(input, WorldActivities.class);
            if (activities == null) throw new WorldLoadException("activities.json: expected a JSON object");
            activities.validate(rooms, npcs);
            return activities;
        } catch (IOException e) {
            throw new WorldLoadException("Cannot read activities.json: " + e.getMessage(), e);
        }
    }

    private void validate(Map<String, Room> rooms, Map<String, Npc> npcs) {
        require(initialDelaySeconds >= 0, "initialDelaySeconds must be nonnegative");
        for (int i = 0; i < defenses.size(); i++) {
            Defense d = defenses.get(i);
            String path = "defenses[" + i + "].";
            require(present(d.name()), path + "name is required");
            require(present(d.roomId()) && rooms.containsKey(d.roomId()), path + "roomId is unknown: " + d.roomId());
            Npc enemy = present(d.enemyId()) ? npcs.get(d.enemyId()) : null;
            if (enemy == null || !enemy.isCombatTarget()) {
                throw new WorldLoadException("activities.json: " + path + "enemyId must name a combat target: " + d.enemyId());
            }
            require(present(d.attackKeyword()) && d.attackKeyword().matches("[a-zA-Z0-9_-]+")
                    && enemy.getKeywords().stream().anyMatch(keyword -> keyword.equalsIgnoreCase(d.attackKeyword())),
                    path + "attackKeyword must match a single enemy keyword");
            require(d.enemyCount() > 0 && d.capacity() > 0, path + "enemyCount and capacity must be positive");
            require(d.durationSeconds() > 0 && d.cooldownSeconds() >= 0, path + "invalid duration or cooldown");
            require(d.warningSeconds() >= 0 && d.warningSeconds() < d.durationSeconds()
                    && (d.warningSeconds() == 0 || present(d.warning())), path + "invalid warningSeconds or missing warning");
            require(d.rewards() != null && d.rewards().xp() >= 0 && d.rewards().gold() >= 0
                    && d.rewards().reputation() >= 0, path + "rewards must specify nonnegative amounts");
            require(d.rewards().reputation() == 0 || reputation != null, path + "reputation reward requires a reputation scale");
            require(present(d.call()) && present(d.victory()) && present(d.failure()), path + "call, victory and failure are required");
        }
        if (reputation == null) return;
        require(present(reputation.name()) && !reputation.ranks().isEmpty()
                && reputation.ranks().getFirst().points() == 0, "reputation requires a name and a rank at 0 points");
        int previous = -1;
        for (var rank : reputation.ranks()) {
            require(present(rank.name()) && rank.points() > previous, "reputation ranks need names and increasing thresholds");
            require(rank.discountPercent() >= 0 && rank.discountPercent() < 100, "discountPercent must be between 0 and 99");
            previous = rank.points();
        }
        for (String id : reputation.merchantIds()) {
            require(npcs.containsKey(id), "unknown reputation merchant: " + id);
        }
        var thresholds = new HashSet<String>();
        for (var greeting : reputation.greetings()) {
            require(present(greeting.npcId()) && npcs.containsKey(greeting.npcId()), "unknown greeting NPC: " + greeting.npcId());
            require(present(greeting.text()) && greeting.points() >= 0, "greeting requires text and nonnegative points");
            require(thresholds.add(greeting.npcId() + ":" + greeting.points()), "duplicate greeting threshold for " + greeting.npcId());
        }
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static void require(boolean condition, String problem) {
        if (!condition) throw new WorldLoadException("activities.json: " + problem);
    }
}
