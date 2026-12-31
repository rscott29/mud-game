package com.scott.tech.mud.mud_game.persistence.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.persistence.cache.PlayerStateCache.CachedActiveQuest;
import com.scott.tech.mud.mud_game.persistence.cache.PlayerStateCache.CachedPlayerState;
import com.scott.tech.mud.mud_game.persistence.entity.AccountEntity;
import com.scott.tech.mud.mud_game.persistence.entity.PlayerProfileEntity;
import com.scott.tech.mud.mud_game.persistence.repository.PlayerProfileRepository;
import com.scott.tech.mud.mud_game.quest.PlayerQuestState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Saves and restores per-player game state (current room, and eventually
 * inventory) so players resume where they left off after reconnecting.
 *
 * <h3>Lifecycle hooks</h3>
 * <ul>
 *   <li><b>Login</b> — {@code LoginHandler} calls {@link #getSavedRoomId} to
 *       restore the player's last room before issuing the welcome response.</li>
 *   <li><b>Disconnect</b> — {@code GameWebSocketHandler.afterConnectionClosed}
 *       calls {@link #saveProfile} to persist the current room before tearing
 *       down the session.</li>
 * </ul>
 */
@Service
@Transactional
public class PlayerProfileService {

    private static final Logger log = LoggerFactory.getLogger(PlayerProfileService.class);
    private static final TypeReference<List<PersistedActiveQuest>> ACTIVE_QUESTS_TYPE = new TypeReference<>() {};

    private final PlayerProfileRepository profileRepository;
    private final ObjectMapper objectMapper;

    public PlayerProfileService(PlayerProfileRepository profileRepository, ObjectMapper objectMapper) {
        this.profileRepository = profileRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Returns the room ID last saved for this player, or empty if no profile
     * exists yet (i.e. first login — the caller should use the world's start room).
     */
    @Transactional(readOnly = true)
    public Optional<String> getSavedRoomId(String username) {
        String key = AccountEntity.usernameKey(username);
        Optional<String> roomId = profileRepository.findById(key)
                .map(profile -> profile.getCurrentRoomId());
        log.debug("getSavedRoomId('{}') -> {}", key, roomId.orElse("(no profile)"));
        return roomId;
    }

    /**
     * Restores level and title from the saved profile onto the player.
     * Safe to call after {@link #getSavedRoomId} during login.
     */
    @Transactional(readOnly = true)
    public void restorePlayerStats(String username, Player player) {
        profileRepository.findById(AccountEntity.usernameKey(username)).ifPresent(p -> {
            player.setLevel(p.getLevel());
            player.setTitle(p.getTitle());
            player.setRace(p.getRace());
            player.setCharacterClass(p.getCharacterClass());
            player.setPronounsSubject(p.getPronounsSubject());
            player.setPronounsObject(p.getPronounsObject());
            player.setPronounsPossessive(p.getPronounsPossessive());
            player.setDescription(p.getDescription());
            player.setModerationFilters(p.getModerationFilters());
            player.setHealth(p.getHealth());
            player.setMaxHealth(p.getMaxHealth());
            player.setMana(p.getMana());
            player.setMaxMana(p.getMaxMana());
            player.setMovement(p.getMovement());
            player.setMaxMovement(p.getMaxMovement());
            if (p.getEquippedItems() != null && !p.getEquippedItems().isBlank()) {
                player.setEquippedItemsSerialized(p.getEquippedItems());
            } else {
                player.setEquippedWeaponId(p.getEquippedWeaponId());
            }
            player.setExperience(p.getExperience());
            player.setGold(p.getGold());
            player.setReputation(p.getReputation());
            if (p.getRecallRoomId() != null && !p.getRecallRoomId().isBlank()) {
                player.setRecallRoomId(p.getRecallRoomId());
            }
            restoreActiveQuests(player, p.getActiveQuests(), username);
            if (p.getDailyQuestDays() != null) {
                try {
                    player.getQuestState().restoreDailyCompletionDays(
                            objectMapper.readValue(p.getDailyQuestDays(), new TypeReference<Map<String, Long>>() {}));
                } catch (JsonProcessingException e) {
                    log.warn("Failed to restore daily quest days for '{}': {}", username, e.getMessage());
                }
            }
            // Restore completed quests
            if (p.getCompletedQuests() != null && !p.getCompletedQuests().isBlank()) {
                for (String questId : p.getCompletedQuests().split(",")) {
                    player.getQuestState().restoreCompletedQuest(questId.trim());
                }
            }
        });
    }

    /**
     * Checks if this is a new player (no profile exists yet).
     */
    @Transactional(readOnly = true)
    public boolean isNewPlayer(String username) {
        return !profileRepository.existsById(AccountEntity.usernameKey(username));
    }

    /**
     * Saves character creation fields for a new player.
     */
    public void saveCharacterCreation(String username, String currentRoomId, String race, 
                                     String characterClass, String pronounsSubject, 
                                     String pronounsObject, String pronounsPossessive, 
                                     String description) {
        String key = AccountEntity.usernameKey(username);
        PlayerProfileEntity profile = profileRepository.findById(key)
                .orElseGet(() -> new PlayerProfileEntity(key, currentRoomId));
        profile.setRace(race);
        profile.setCharacterClass(characterClass);
        profile.setPronounsSubject(pronounsSubject);
        profile.setPronounsObject(pronounsObject);
        profile.setPronounsPossessive(pronounsPossessive);
        profile.setDescription(description);
        profile.setLastSeenAt(Instant.now());
        profileRepository.save(profile);
        log.debug("Saved character creation for '{}': race='{}' class='{}' pronouns='{}/{}/{}'", 
                  key, race, characterClass, pronounsSubject, pronounsObject, pronounsPossessive);
    }

    /**
     * Creates or updates the player's profile with their current room and the
     * current timestamp.  Safe to call on every disconnect.
     */
    public void saveProfile(String username, String currentRoomId, int level, String title) {
        String key = AccountEntity.usernameKey(username);
        PlayerProfileEntity profile = profileRepository.findById(key)
                .orElseGet(() -> new PlayerProfileEntity(key, currentRoomId));
        profile.setCurrentRoomId(currentRoomId);
        profile.setLevel(level);
        profile.setTitle(title);
        profile.setLastSeenAt(Instant.now());
        profileRepository.save(profile);
        log.debug("Saved profile for '{}': room='{}' level={}", key, currentRoomId, level);
    }

    public void saveProfile(Player player) {
        if (player == null || player.getName() == null) {
            return;
        }
        String key = AccountEntity.usernameKey(player.getName());
        PlayerProfileEntity profile = profileRepository.findById(key)
                .orElseGet(() -> new PlayerProfileEntity(key, player.getCurrentRoomId()));
        profile.setCurrentRoomId(player.getCurrentRoomId());
        profile.setLevel(player.getLevel());
        profile.setTitle(player.getTitle());
        profile.setRace(player.getRace());
        profile.setCharacterClass(player.getCharacterClass());
        profile.setPronounsSubject(player.getPronounsSubject());
        profile.setPronounsObject(player.getPronounsObject());
        profile.setPronounsPossessive(player.getPronounsPossessive());
        profile.setDescription(player.getDescription());
        profile.setModerationFilters(player.getModerationFilters());
        profile.setHealth(player.getHealth());
        profile.setMaxHealth(player.getMaxHealth());
        profile.setMana(player.getMana());
        profile.setMaxMana(player.getMaxMana());
        profile.setMovement(player.getMovement());
        profile.setMaxMovement(player.getMaxMovement());
        profile.setEquippedWeaponId(player.getEquippedWeaponId());
        profile.setEquippedItems(player.getEquippedItemsSerialized());
        profile.setRecallRoomId(player.getRecallRoomId());
        profile.setExperience(player.getExperience());
        profile.setGold(player.getGold());
        profile.setReputation(player.getReputation());
        writeQuestState(profile, player.getQuestState());
        profile.setLastSeenAt(Instant.now());
        profileRepository.save(profile);
        log.debug("Saved full profile for '{}': room='{}' hp={}/{} mp={}/{} mv={}/{} xp={} gold={}",
                key,
                player.getCurrentRoomId(),
                player.getHealth(), player.getMaxHealth(),
                player.getMana(), player.getMaxMana(),
                player.getMovement(), player.getMaxMovement(),
            player.getExperience(),
            player.getGold());
    }

    /** Backwards-compatible overload that preserves existing level/title. */
    public void saveProfile(String username, String currentRoomId) {
        String key = AccountEntity.usernameKey(username);
        PlayerProfileEntity profile = profileRepository.findById(key)
                .orElseGet(() -> new PlayerProfileEntity(key, currentRoomId));
        profile.setCurrentRoomId(currentRoomId);
        profile.setLastSeenAt(Instant.now());
        profileRepository.save(profile);
        log.debug("Saved profile for '{}': room='{}'", key, currentRoomId);
    }

    /**
     * Saves a player profile from cached state (used by the persistence scheduler).
     */
    public void saveFromCache(CachedPlayerState state) {
        if (state == null || state.name() == null) {
            return;
        }
        String key = AccountEntity.usernameKey(state.name());
        PlayerProfileEntity profile = profileRepository.findById(key)
                .orElseGet(() -> new PlayerProfileEntity(key, state.currentRoomId()));
        profile.setCurrentRoomId(state.currentRoomId());
        profile.setLevel(state.level());
        profile.setTitle(state.title());
        profile.setRace(state.race());
        profile.setCharacterClass(state.characterClass());
        profile.setPronounsSubject(state.pronounsSubject());
        profile.setPronounsObject(state.pronounsObject());
        profile.setPronounsPossessive(state.pronounsPossessive());
        profile.setDescription(state.description());
        profile.setModerationFilters(state.moderationFilters());
        profile.setHealth(state.health());
        profile.setMaxHealth(state.maxHealth());
        profile.setMana(state.mana());
        profile.setMaxMana(state.maxMana());
        profile.setMovement(state.movement());
        profile.setMaxMovement(state.maxMovement());
        profile.setEquippedWeaponId(state.equippedWeaponId());
        profile.setEquippedItems(state.equippedItems());
        profile.setRecallRoomId(state.recallRoomId());
        profile.setExperience(state.experience());
        profile.setReputation(state.reputation());
        profile.setGold(state.gold() == null ? 0 : state.gold());
        profile.setActiveQuests(serializeCachedActiveQuests(state.activeQuests(), key));
        writeCompletions(profile, state.completedQuests(), state.dailyCompletionDays());
        profile.setLastSeenAt(state.cachedAt());
        profileRepository.save(profile);
        log.debug("Saved profile from cache for '{}': room='{}'", key, state.currentRoomId());
    }

    /** Persist quest resets, including in-progress objectives and daily eligibility. */
    public void updateQuestState(String username, PlayerQuestState state) {
        profileRepository.findById(AccountEntity.usernameKey(username)).ifPresent(profile -> {
            writeQuestState(profile, state);
            profile.setLastSeenAt(Instant.now());
            profileRepository.save(profile);
        });
    }

    private void writeQuestState(PlayerProfileEntity profile, PlayerQuestState state) {
        profile.setActiveQuests(serializeActiveQuests(state.getActiveQuests(), profile.getUsername()));
        writeCompletions(profile, state.getCompletedQuests(), state.getDailyCompletionDays());
    }

    private void writeCompletions(PlayerProfileEntity profile, Collection<String> completed, Map<String, Long> days) {
        profile.setCompletedQuests(completed == null || completed.isEmpty() ? null : String.join(",", completed));
        try {
            profile.setDailyQuestDays(days == null || days.isEmpty() ? null : objectMapper.writeValueAsString(days));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize daily quest days for " + profile.getUsername(), e);
        }
    }

    private void restoreActiveQuests(Player player, String serializedActiveQuests, String username) {
        if (serializedActiveQuests == null || serializedActiveQuests.isBlank()) {
            return;
        }
        try {
            List<PersistedActiveQuest> activeQuests =
                    objectMapper.readValue(serializedActiveQuests, ACTIVE_QUESTS_TYPE);
            for (PersistedActiveQuest activeQuest : activeQuests) {
                player.getQuestState().restoreActiveQuest(
                        activeQuest.questId(),
                        activeQuest.currentObjectiveId(),
                        activeQuest.objectiveProgress(),
                        activeQuest.dialogueStage());
            }
        } catch (IOException e) {
            log.warn("Failed to restore active quests for '{}': {}", username, e.getMessage());
        }
    }

    private String serializeActiveQuests(Collection<PlayerQuestState.ActiveQuest> activeQuests, String username) {
        if (activeQuests == null || activeQuests.isEmpty()) {
            return null;
        }
        List<PersistedActiveQuest> persisted = activeQuests.stream()
                .map(activeQuest -> new PersistedActiveQuest(
                        activeQuest.getQuestId(),
                        activeQuest.getCurrentObjectiveId(),
                        activeQuest.getObjectiveProgress(),
                        activeQuest.getDialogueStage()))
                .toList();
        return writeActiveQuestJson(persisted, username);
    }

    private String serializeCachedActiveQuests(List<CachedActiveQuest> activeQuests, String username) {
        if (activeQuests == null || activeQuests.isEmpty()) {
            return null;
        }
        List<PersistedActiveQuest> persisted = activeQuests.stream()
                .map(activeQuest -> new PersistedActiveQuest(
                        activeQuest.questId(),
                        activeQuest.currentObjectiveId(),
                        activeQuest.objectiveProgress(),
                        activeQuest.dialogueStage()))
                .toList();
        return writeActiveQuestJson(persisted, username);
    }

    private String writeActiveQuestJson(List<PersistedActiveQuest> activeQuests, String username) {
        try {
            return objectMapper.writeValueAsString(activeQuests);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize active quests for '" + username + "'", e);
        }
    }

    private record PersistedActiveQuest(
            String questId,
            String currentObjectiveId,
            int objectiveProgress,
            int dialogueStage
    ) {}
}
