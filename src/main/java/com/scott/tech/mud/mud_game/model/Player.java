package com.scott.tech.mud.mud_game.model;

import com.scott.tech.mud.mud_game.quest.PlayerQuestState;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

public class Player {

    public static final int DEFAULT_MAX_HEALTH = 100;
    public static final int DEFAULT_MAX_MANA = 50;
    public static final int DEFAULT_MAX_MOVEMENT = 100;

    private static final String DEFAULT_TITLE = "Adventurer";
    private static final String DEFAULT_RACE = "Human";
    private static final String DEFAULT_CLASS = "Adventurer";

    private final @NonNull String id;
    private @NonNull String name;
    private @NonNull String currentRoomId;
    private int level = 1;
    private @NonNull String title = DEFAULT_TITLE;
    private @NonNull String race = DEFAULT_RACE;
    private @NonNull String characterClass = DEFAULT_CLASS;
    private @NonNull String pronounsSubject = "they";
    private @NonNull String pronounsObject = "them";
    private @NonNull String pronounsPossessive = "their";
    private String description;
    private int health = DEFAULT_MAX_HEALTH;
    private int maxHealth = DEFAULT_MAX_HEALTH;
    private int mana = DEFAULT_MAX_MANA;
    private int maxMana = DEFAULT_MAX_MANA;
    private int movement = DEFAULT_MAX_MOVEMENT;
    private int maxMovement = DEFAULT_MAX_MOVEMENT;
    private int experience = 0;
    private int gold = 0;
    private int reputation;
    private boolean god = false;
    private boolean moderator = false;
    private boolean resting = false;
    private int will = 0;
    private final @NonNull List<Item> inventory = new CopyOnWriteArrayList<>();
    private final Map<EquipmentSlot, String> equippedItemIds = new EnumMap<>(EquipmentSlot.class);
    private @NonNull String recallRoomId;
    private @NonNull ModerationPreferences moderationPreferences = ModerationPreferences.defaults();
    private final @NonNull PlayerQuestState questState = new PlayerQuestState();

    public Player(String id, String name, String startRoomId) {
        this.id            = Objects.requireNonNull(id);
        this.name          = Objects.requireNonNull(name);
        this.currentRoomId = Objects.requireNonNull(startRoomId);
        this.recallRoomId  = this.currentRoomId;
    }

    public @NonNull String getId()                 { return id; }
    public @NonNull String getName()               { return name; }
    public @NonNull String getCurrentRoomId()      { return currentRoomId; }
    public int    getLevel()              { return level; }
    public @NonNull String getTitle()              { return title; }
    public @NonNull String getRace()               { return race; }
    public @NonNull String getCharacterClass()     { return characterClass; }
    public @NonNull String getPronounsSubject()    { return pronounsSubject; }
    public @NonNull String getPronounsObject()     { return pronounsObject; }
    public @NonNull String getPronounsPossessive() { return pronounsPossessive; }
    public @Nullable String getDescription()       { return description; }
    public int getHealth()                { return health; }
    public int getMaxHealth()             { return maxHealth; }
    public int getMana()                  { return mana; }
    public int getMaxMana()               { return maxMana; }
    public int getMovement()              { return movement; }
    public int getMaxMovement()           { return maxMovement; }
    public int getExperience()            { return experience; }
    public int getGold()                  { return gold; }
    public boolean isGod()                { return god; }
    public boolean isModerator()          { return moderator; }
    public boolean isResting()            { return resting; }
    public boolean isDead()               { return health <= 0; }
    public boolean isAlive()              { return health > 0; }
    public int getWill()                  { return will; }
    public int getFragmentChanceBonusPercent() { return will * 3; }
    public @NonNull List<Item> getInventory()      { return inventory; }
    public @Nullable String getEquippedWeaponId()  { return equippedItemIds.get(EquipmentSlot.MAIN_WEAPON); }
    public @NonNull String getRecallRoomId()       { return recallRoomId; }
    public @NonNull ModerationPreferences getModerationPreferences() { return moderationPreferences; }
    public @NonNull String getModerationFilters()  { return moderationPreferences.serialize(); }
    public @NonNull PlayerQuestState getQuestState() { return questState; }

    public void setName(String name)                     { this.name = Objects.requireNonNull(name); }
    public void setCurrentRoomId(String currentRoomId)   { this.currentRoomId = Objects.requireNonNull(currentRoomId); }
    public void setLevel(int level)                      { this.level = level; }
    public void setTitle(String title)                   { this.title = title == null ? DEFAULT_TITLE : title; }
    public void setRace(String race)                     { this.race = race == null ? DEFAULT_RACE : race; }
    public void setCharacterClass(String characterClass) {
        String canonical = CharacterClassNames.canonicalizeStoredClassName(characterClass);
        this.characterClass = canonical == null ? DEFAULT_CLASS : canonical;
    }
    public void setPronounsSubject(String value) {
        this.pronounsSubject = value == null ? "they" : value;
    }
    public void setPronounsObject(String value) {
        this.pronounsObject = value == null ? "them" : value;
    }
    public void setPronounsPossessive(String value) {
        this.pronounsPossessive = value == null ? "their" : value;
    }
    public void setDescription(String description)       { this.description = description; }
    public void setHealth(int health)                    { this.health = health; }
    public void setMaxHealth(int maxHealth)              { this.maxHealth = maxHealth; }
    public void setMana(int mana)                        { this.mana = mana; }
    public void setMaxMana(int maxMana)                  { this.maxMana = maxMana; }
    public void setMovement(int movement)                { this.movement = movement; }
    public void setMaxMovement(int maxMovement)          { this.maxMovement = maxMovement; }
    public void setExperience(int experience)            { this.experience = experience; }
    public void addExperience(int xp)                    { this.experience += xp; }
    public void setGold(int gold)                        { this.gold = Math.max(0, gold); }
    public int getReputation() { return reputation; }
    public void setReputation(int points) { reputation = Math.max(0, points); }
    public void addGold(int gold) {
        if (gold > 0) {
            this.gold += gold;
        }
    }
    public boolean spendGold(int gold) {
        if (gold <= 0 || this.gold < gold) {
            return false;
        }
        this.gold -= gold;
        return true;
    }
    public void setGod(boolean god)                      { this.god = god; }
    public void setModerator(boolean moderator)          { this.moderator = moderator; }
    public void setResting(boolean resting)              { this.resting = resting; }
    public void setWill(int will)                        { this.will = will; }
    public void setEquippedWeaponId(String itemId)       { setEquippedItemId(EquipmentSlot.MAIN_WEAPON, itemId); }
    public void setRecallRoomId(String recallRoomId)     { this.recallRoomId = Objects.requireNonNull(recallRoomId); }
    public void setModerationPreferences(ModerationPreferences moderationPreferences) {
        this.moderationPreferences = moderationPreferences == null
                ? ModerationPreferences.defaults()
                : moderationPreferences;
    }
    public void setModerationFilters(String moderationFilters) {
        this.moderationPreferences = ModerationPreferences.fromSerialized(moderationFilters);
    }

    /** Snapshot of the item IDs held when building a room or inventory view. */
    public Set<String> inventoryItemIds() {
        return inventory.stream().map(item -> item.getId()).collect(Collectors.toSet());
    }

    /** Returns the currently equipped weapon, if any and still in inventory. */
    public Optional<Item> getEquippedWeapon() {
        return getEquippedItem(EquipmentSlot.MAIN_WEAPON);
    }

    public Optional<Item> getEquippedItem(EquipmentSlot slot) {
        if (slot == null) {
            return Optional.empty();
        }

        String equippedItemId = equippedItemIds.get(slot);
        if (equippedItemId == null) {
            return Optional.empty();
        }

        return inventory.stream()
                .filter(item -> item.getId().equals(equippedItemId))
                .findFirst();
    }

    public Optional<EquipmentSlot> getEquippedSlot(Item item) {
        if (item == null) {
            return Optional.empty();
        }

        return equippedItemIds.entrySet().stream()
                .filter(entry -> item.getId().equals(entry.getValue()))
                .map(entry -> entry.getKey())
                .findFirst();
    }

    public Map<EquipmentSlot, String> getEquippedItemIds() {
        Map<EquipmentSlot, String> snapshot = new EnumMap<>(EquipmentSlot.class);
        snapshot.putAll(equippedItemIds);
        return Collections.unmodifiableMap(snapshot);
    }

    public Map<EquipmentSlot, Item> getEquippedItems() {
        Map<EquipmentSlot, Item> equippedItems = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            getEquippedItem(slot).ifPresent(item -> equippedItems.put(slot, item));
        }
        return Collections.unmodifiableMap(equippedItems);
    }

    public void setEquippedItemId(EquipmentSlot slot, String itemId) {
        if (slot == null) {
            return;
        }
        if (itemId == null || itemId.isBlank()) {
            equippedItemIds.remove(slot);
            return;
        }
        equippedItemIds.put(slot, itemId);
    }

    public String getEquippedItemsSerialized() {
        return equippedItemIds.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey().id() + "=" + entry.getValue())
                .reduce((left, right) -> left + ";" + right)
                .orElse(null);
    }

    public void setEquippedItemsSerialized(String serialized) {
        equippedItemIds.clear();
        if (serialized == null || serialized.isBlank()) {
            return;
        }

        for (String pair : serialized.split(";")) {
            String trimmedPair = pair.trim();
            if (trimmedPair.isEmpty()) {
                continue;
            }

            int equalsIndex = trimmedPair.indexOf('=');
            if (equalsIndex <= 0 || equalsIndex == trimmedPair.length() - 1) {
                continue;
            }

            String slotValue = trimmedPair.substring(0, equalsIndex).trim();
            String itemId = trimmedPair.substring(equalsIndex + 1).trim();
            EquipmentSlot.fromString(slotValue)
                    .ifPresent(slot -> setEquippedItemId(slot, itemId));
        }
    }

    /** Replaces the entire inventory (used when loading from the database on login). */
    public void setInventory(List<Item> items) {
        inventory.clear();
        if (items != null) {
            items.forEach(this::addToInventory);
        }
        clearMissingEquipment();
    }

    public void addToInventory(Item item) {
        if (item == null) {
            return;
        }
        boolean alreadyHeld = inventory.stream().anyMatch(i -> i.getId().equals(item.getId()));
        if (!alreadyHeld) {
            inventory.add(item);
        }
    }

    public boolean removeFromInventory(Item item) {
        boolean removed = inventory.remove(item);
        if (removed && item != null) {
            equippedItemIds.entrySet().removeIf(entry -> item.getId().equals(entry.getValue()));
        }
        return removed;
    }

    public void clearMissingEquipment() {
        equippedItemIds.entrySet().removeIf(entry -> inventory.stream()
                .noneMatch(item -> item.getId().equals(entry.getValue())));
    }

    /** 
     * Finds an inventory item whose keywords match the given input (case-insensitive).
     * Prioritizes exact keyword matches over partial/description matches.
     */
    public Optional<Item> findInInventory(String keyword) {
        if (keyword == null) return Optional.empty();
        
        // First pass: find items with exact keyword match
        Optional<Item> exactMatch = inventory.stream()
                .filter(i -> i.hasExactKeyword(keyword))
                .findFirst();
        if (exactMatch.isPresent()) {
            return exactMatch;
        }
        
        // Second pass: fall back to partial/description matching
        return inventory.stream().filter(i -> i.matchesKeyword(keyword)).findFirst();
    }

    /**
     * Returns a Pronouns value object built from this player's pronoun fields.
     */
    public Pronouns getPronouns() {
        // Derive reflexive from object (him->himself, her->herself, them->themself)
        String reflexive = switch (pronounsObject) {
            case "him" -> "himself";
            case "her" -> "herself";
            case "them" -> "themself";
            case "it" -> "itself";
            default -> pronounsObject + "self";
        };
        return new Pronouns(pronounsSubject, pronounsObject, pronounsPossessive, reflexive);
    }

    /**
     * Sets all pronoun fields from a Pronouns value object.
     */
    public void setPronouns(Pronouns pronouns) {
        if (pronouns != null) {
            setPronounsSubject(pronouns.subject());
            setPronounsObject(pronouns.object());
            setPronounsPossessive(pronouns.possessive());
        }
    }

    public boolean blocksModerationCategory(ModerationCategory category) {
        if (!canManageModeration()) {
            return ModerationPreferences.defaults().blocks(category);
        }
        return moderationPreferences.blocks(category);
    }

    public boolean canManageModeration() {
        return god || moderator;
    }
}
