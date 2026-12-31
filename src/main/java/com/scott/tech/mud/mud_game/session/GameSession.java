package com.scott.tech.mud.mud_game.session;

import com.scott.tech.mud.mud_game.consumable.ActiveConsumableEffect;
import com.scott.tech.mud.mud_game.exception.SessionStateException;
import com.scott.tech.mud.mud_game.model.Direction;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.model.Reputation;
import com.scott.tech.mud.mud_game.model.Room;
import com.scott.tech.mud.mud_game.model.Shop;
import com.scott.tech.mud.mud_game.model.SessionState;
import com.scott.tech.mud.mud_game.world.WorldService;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Represents one connected player's session.
 *
 * Pre-game state machine:
 *   AWAITING_USERNAME → AWAITING_PASSWORD / AWAITING_CREATION_CONFIRM
 *   → AWAITING_CREATION_PASSWORD → PLAYING
 *
 * In-game: PLAYING → DISCONNECTED (terminal)
 */
public class GameSession {

    private final String sessionId;
    private final Player player;
    private final WorldService worldService;
    private SessionState state;
    /** Username being verified or created during the login phase; cleared on PLAYING. */
    private String pendingUsername;
    /** Hidden exits the player has discovered, keyed by room id. */
    private final Map<String, Set<Direction>> discoveredExits = new HashMap<>();
    /** Exit locks applied by runtime encounters, keyed by room id and direction. */
    private final Map<String, Map<Direction, String>> blockedExits = new HashMap<>();
    /** NPC IDs currently following this player. */
    private final Set<String> followingNpcs = new HashSet<>();
    /** Most recent NPC the player talked to, used for follow-up commands like accept. */
    private String lastTalkedNpcId;
    /** Monotonic counter used to invalidate delayed room-flavor messages after the player acts again. */
    private final AtomicLong actionRevision = new AtomicLong();
    /** Monotonic counter used to invalidate stale inactivity timeout tasks after the player sends input again. */
    private final AtomicLong activityRevision = new AtomicLong();
    /** True when this connection is being seamlessly replaced and should skip normal disconnect cleanup. */
    private boolean suppressDisconnectCleanup;
    /** Timed consumable effects currently active on this session. */
    private final CopyOnWriteArrayList<ActiveConsumableEffect> activeConsumableEffects = new CopyOnWriteArrayList<>();
    /**
     * Per-session token bucket that smooths out command bursts.
     * Capacity 20 with a 10-token/sec refill: comfortable for human play and macros,
     * but blocks pathological flooding (e.g. broken clients) before it hits the engine.
     */
    private final TokenBucket commandBucket = new TokenBucket(20, 10.0);

    public GameSession(String sessionId, Player player, WorldService worldService) {
        this.sessionId    = sessionId;
        this.player       = player;
        this.worldService = worldService;
        this.state        = SessionState.AWAITING_USERNAME;
    }

    /**
     * Transitions this session to a new state.
     *
     * @throws SessionStateException if the current state is DISCONNECTED (terminal).
     */
    public void transition(SessionState newState) {
        if (this.state == SessionState.DISCONNECTED) {
            throw new SessionStateException(
                "Session " + sessionId + " is already DISCONNECTED and cannot transition to " + newState);
        }
        this.state = newState;
    }

    public Room getCurrentRoom() {
        return worldService.getRoom(player.getCurrentRoomId());
    }

    public Reputation reputationRules() {
        var activities = worldService.getActivities();
        return activities == null ? null : activities.reputation();
    }

    public int shopDiscount(Shop shop) {
        Reputation rules = reputationRules();
        return rules == null ? 0 : rules.discount(player.getReputation(), shop.getMerchantNpcId());
    }

    public Shop currentShop() {
        Room room = getCurrentRoom();
        Shop shop = room == null ? null : room.getShop();
        return shop == null ? null : shop.discountedBy(shopDiscount(shop));
    }

    /** Convenience accessor so commands don't need to reach through WorldService. */
    public Room getRoom(String id) {
        return worldService.getRoom(id);
    }

    // ----- accessors -----
    public String getSessionId()         { return sessionId; }
    public Player getPlayer()            { return player; }
    public SessionState getState()       { return state; }
    public WorldService getWorldService(){ return worldService; }
    public String getPendingUsername()   { return pendingUsername; }
    public void setPendingUsername(String u) { this.pendingUsername = u; }
    public String getLastTalkedNpcId()   { return lastTalkedNpcId; }
    public void setLastTalkedNpcId(String npcId) { this.lastTalkedNpcId = npcId; }
    public long getActionRevision()      { return actionRevision.get(); }
    public long getActivityRevision()    { return activityRevision.get(); }
    public boolean isSuppressDisconnectCleanup() { return suppressDisconnectCleanup; }
    public void setSuppressDisconnectCleanup(boolean suppressDisconnectCleanup) {
        this.suppressDisconnectCleanup = suppressDisconnectCleanup;
    }
    public java.util.List<ActiveConsumableEffect> getActiveConsumableEffects() { return java.util.List.copyOf(activeConsumableEffects); }

    /** Records that the player has taken another in-game action. */
    public long recordPlayerAction() {
        return actionRevision.incrementAndGet();
    }

    /** Records any inbound player activity that should reset the idle timeout. */
    public long recordActivity() {
        return activityRevision.incrementAndGet();
    }

    public boolean hasActiveConsumableEffects() {
        return !activeConsumableEffects.isEmpty();
    }

    /**
     * Attempts to consume one command token. Returns false if the player is currently
     * over the per-session command rate limit.
     */
    public boolean tryConsumeCommandToken() {
        return commandBucket.tryConsume();
    }

    public void addActiveConsumableEffect(ActiveConsumableEffect effect) {
        if (effect != null) {
            activeConsumableEffects.add(effect);
        }
    }

    public void setActiveConsumableEffects(Collection<ActiveConsumableEffect> effects) {
        activeConsumableEffects.clear();
        if (effects != null) {
            activeConsumableEffects.addAll(effects.stream()
                    .filter(effect -> effect != null && !effect.isExpired())
                    .toList());
        }
    }

    public void restoreActiveConsumableEffects(Collection<ActiveConsumableEffect> effects) {
        Instant now = Instant.now();
        setActiveConsumableEffects(effects == null ? java.util.List.of() : effects.stream()
                .map(effect -> effect == null ? null : effect.resume(now))
                .toList());
    }

    public void clearActiveConsumableEffects() {
        activeConsumableEffects.clear();
    }

    // ----- discovered hidden exits -----

    public Set<Direction> getDiscoveredHiddenExits(String roomId) {
        return Collections.unmodifiableSet(
                discoveredExits.getOrDefault(roomId, Collections.emptySet()));
    }

    public boolean hasDiscoveredExit(String roomId, Direction dir) {
        Set<Direction> set = discoveredExits.get(roomId);
        return set != null && set.contains(dir);
    }

    public boolean discoverExit(String roomId, Direction dir) {
        return discoveredExits.computeIfAbsent(roomId, k -> EnumSet.noneOf(Direction.class)).add(dir);
    }

    /** Removes a previously discovered exit from memory. */
    public boolean removeDiscoveredExit(String roomId, Direction dir) {
        Set<Direction> set = discoveredExits.get(roomId);
        if (set == null) {
            return false;
        }
        return set.remove(dir);
    }

    public void blockExit(String roomId, Direction dir, String message) {
        if (roomId == null || dir == null || message == null || message.isBlank()) {
            return;
        }
        blockedExits.computeIfAbsent(roomId, ignored -> new EnumMap<>(Direction.class))
                .put(dir, message);
    }

    public boolean unblockExit(String roomId, Direction dir) {
        Map<Direction, String> roomLocks = blockedExits.get(roomId);
        if (roomLocks == null) {
            return false;
        }
        boolean removed = roomLocks.remove(dir) != null;
        if (roomLocks.isEmpty()) {
            blockedExits.remove(roomId);
        }
        return removed;
    }

    public String getBlockedExitMessage(String roomId, Direction dir) {
        Map<Direction, String> roomLocks = blockedExits.get(roomId);
        if (roomLocks == null) {
            return null;
        }
        return roomLocks.get(dir);
    }

    /** Bulk-restores persisted discovered exits at login. */
    public void restoreDiscoveredExits(java.util.Map<String, Set<Direction>> saved) {
        if (saved == null || saved.isEmpty()) {
            return;
        }
        saved.forEach((roomId, dirs) -> {
            if (dirs == null || dirs.isEmpty()) {
                return;
            }
            dirs.forEach(dir -> discoveredExits
                    .computeIfAbsent(roomId, k -> EnumSet.noneOf(Direction.class))
                    .add(dir));
        });
    }

    // ----- following NPCs -----

    public Set<String> getFollowingNpcs() {
        return Collections.unmodifiableSet(followingNpcs);
    }

    public boolean addFollower(String npcId) {
        return followingNpcs.add(npcId);
    }

    public boolean removeFollower(String npcId) {
        return followingNpcs.remove(npcId);
    }

    public boolean isFollowing(String npcId) {
        return followingNpcs.contains(npcId);
    }

    public void clearFollowers() {
        followingNpcs.clear();
    }

    /** Bulk-restores persisted followers at login, moving them to the player's room. */
    public void restoreFollowers(java.util.Collection<String> npcIds) {
        if (npcIds == null || npcIds.isEmpty()) {
            return;
        }
        
        Room playerRoom = getCurrentRoom();
        String playerRoomId = player.getCurrentRoomId();
        
        for (String npcId : npcIds) {
            followingNpcs.add(npcId);
            
            // Find the NPC's current room and move them to the player's room
            if (playerRoom != null) {
                String npcRoomId = worldService.getNpcRoomId(npcId);
                if (npcRoomId != null && !npcRoomId.equals(playerRoomId)) {
                    worldService.moveNpc(npcId, npcRoomId, playerRoomId);
                }
            }
        }
    }
}
