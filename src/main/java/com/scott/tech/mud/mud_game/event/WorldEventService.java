package com.scott.tech.mud.mud_game.event;

import com.scott.tech.mud.mud_game.combat.CombatState;
import com.scott.tech.mud.mud_game.combat.event.NpcDamaged;
import com.scott.tech.mud.mud_game.combat.event.StopCombatLoopEvent;
import com.scott.tech.mud.mud_game.command.core.CommandResult;
import com.scott.tech.mud.mud_game.config.Messages;
import com.scott.tech.mud.mud_game.dto.GameResponse;
import com.scott.tech.mud.mud_game.model.Npc;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.persistence.cache.PlayerStateCache;
import com.scott.tech.mud.mud_game.service.LevelingService;
import com.scott.tech.mud.mud_game.session.GameSession;
import com.scott.tech.mud.mud_game.session.GameSessionManager;
import com.scott.tech.mud.mud_game.websocket.WorldBroadcaster;
import com.scott.tech.mud.mud_game.websocket.WsMessageSender;
import com.scott.tech.mud.mud_game.world.WorldService;
import com.scott.tech.mud.mud_game.world.WorldActivities;
import com.scott.tech.mud.mud_game.world.WorldActivities.Defense;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Runs a world-defined rotation of shared defenses, one encounter at a time. */
@Service
public class WorldEventService {
    private final WorldService world;
    private final GameSessionManager sessions;
    private final WorldBroadcaster broadcaster;
    private final WsMessageSender sender;
    private final CombatState combat;
    private final ApplicationEventPublisher events;
    private final LevelingService leveling;
    private final PlayerStateCache cache;
    private final Clock clock;
    private final WorldActivities activities;
    private int nextIndex;
    private Instant nextStart;
    private Raid active;

    private static final class Raid {
        final Defense definition;
        final Instant deadline;
        final Set<String> spawned = new HashSet<>();
        final Set<String> remaining = new HashSet<>();
        final Set<String> informedSessions = new HashSet<>();
        final Set<String> defenders = new HashSet<>();
        final Set<String> contributors = new HashSet<>();
        boolean warned;

        Raid(Defense definition, Instant start) {
            this.definition = definition;
            this.deadline = start.plusSeconds(definition.durationSeconds());
        }
    }

    public WorldEventService(WorldService world, GameSessionManager sessions, WorldBroadcaster broadcaster,
                             WsMessageSender sender, CombatState combat, ApplicationEventPublisher events,
                             LevelingService leveling, PlayerStateCache cache, Clock clock) {
        this.world = world;
        this.sessions = sessions;
        this.broadcaster = broadcaster;
        this.sender = sender;
        this.combat = combat;
        this.events = events;
        this.leveling = leveling;
        this.cache = cache;
        this.clock = clock;
        this.activities = world.getActivities();
    }

    public synchronized CommandResult command(GameSession session, String input) {
        Instant now = clock.instant();
        if (activities.defenses().isEmpty()) return message(Messages.get("event.disabled"));
        Defense next = activities.defenses().get(nextIndex);
        String action = input.strip().toLowerCase(Locale.ROOT);
        Player player = session.getPlayer();
        if (action.equals("start") && player.isGod()) {
            if (active != null) return error(Messages.get("event.active"));
            nextStart = now;
            return message(Messages.fmt("event.start", "name", next.name()));
        }
        if (!Set.of("", "status", "join", "leave").contains(action)) {
            return error(Messages.get("event.usage"));
        }
        if (active == null) {
            if (nextStart == null) nextStart = now.plusSeconds(activities.initialDelaySeconds());
            return message(Messages.fmt("event.next", "name", next.name(), "time", countdown(now, nextStart)));
        }
        if (!now.isBefore(active.deadline) || active.remaining.isEmpty()) {
            return message(Messages.get("event.ended"));
        }

        String name = account(player);
        if (action.equals("leave")) {
            if (!active.defenders.remove(name)) return error(Messages.get("event.not_joined"));
            active.contributors.remove(name);
            return message(Messages.get("event.left"));
        }
        if (action.equals("join") && !active.defenders.contains(name)) {
            if (player.isDead()) return error(Messages.get("event.dead"));
            int capacity = active.definition.capacity();
            if (active.defenders.size() >= capacity) {
                active.defenders.removeIf(id -> sessions.findPlayingByName(id).isEmpty());
                active.contributors.retainAll(active.defenders);
            }
            if (active.defenders.size() >= capacity) return error(Messages.get("event.full"));
            active.defenders.add(name);
        }
        active.informedSessions.add(session.getSessionId());
        return message(status(active, session, now));
    }

    private String status(Raid raid, GameSession session, Instant now) {
        Player player = session.getPlayer();
        String name = account(player);
        String prompt = "<code>event join</code>";
        if (raid.defenders.contains(name)) {
            Defense d = raid.definition;
            String instruction = d.roomId().equals(player.getCurrentRoomId())
                    ? "<code>attack " + d.attackKeyword() + "</code>"
                    : Messages.fmt("event.travel", "room", world.getRoom(d.roomId()).getName());
            prompt = Messages.get(raid.contributors.contains(name) ? "event.credited" : "event.joined")
                    + " " + instruction + " · <code>event leave</code>";
        }
        return notice(raid, now, prompt);
    }

    // Combat holds an encounter lock here. Only record progress, never send or acquire session locks.
    @EventListener
    public synchronized void onDamage(NpcDamaged hit) {
        if (active == null || !active.remaining.contains(hit.npcId())
                || !clock.instant().isBefore(active.deadline)) return;
        Player player = hit.attacker().getPlayer();
        String name = account(player);
        if (active.defenders.contains(name) && active.definition.roomId().equals(player.getCurrentRoomId())) {
            active.contributors.add(name);
        }
        if (hit.defeated()) active.remaining.remove(hit.npcId());
    }

    @Scheduled(fixedDelay = 1000)
    public void tick() {
        if (activities.defenses().isEmpty()) return;
        Runnable notification = advance(clock.instant());
        if (notification != null) notification.run();
    }

    // Detach a finished raid exactly once. Delivery and cleanup run outside the state lock.
    private synchronized Runnable advance(Instant now) {
        if (active == null) {
            if (nextStart != null && now.isBefore(nextStart)) return null;
            var online = sessions.getPlayingSessions();
            if (online.isEmpty()) return null;
            if (nextStart == null) nextStart = now.plusSeconds(activities.initialDelaySeconds());
            if (now.isBefore(nextStart)) return null;

            Defense definition = activities.defenses().get(nextIndex);
            Raid raid = new Raid(definition, now);
            for (int i = 0; i < definition.enemyCount(); i++) {
                world.spawnTemporaryNpc(definition.enemyId(), definition.roomId()).ifPresent(npc -> raid.spawned.add(npc.getId()));
            }
            if (raid.spawned.size() != definition.enemyCount()) {
                scheduleNext(raid.definition, now);
                return () -> cleanup(raid);
            }
            raid.remaining.addAll(raid.spawned);
            active = raid;
            online.forEach(session -> raid.informedSessions.add(session.getSessionId()));
            String opening = notice(raid, now, "<code>event join</code>");
            return () -> announce(opening);
        }

        Raid raid = active;
        boolean won = raid.remaining.isEmpty();
        if (won || !now.isBefore(raid.deadline)) {
            active = null;
            scheduleNext(raid.definition, now);
            return () -> finish(raid, won);
        }
        int warning = raid.definition.warningSeconds();
        if (warning > 0 && !raid.warned && !now.isBefore(raid.deadline.minusSeconds(warning))) {
            raid.warned = true;
            return () -> announce(raid.definition.warning() + " <code>event</code>");
        }
        // A player connecting mid-raid gets the current timer and their own enlistment status.
        Map<String, GameResponse> invitations = new HashMap<>();
        for (GameSession session : sessions.getPlayingSessions()) {
            if (raid.informedSessions.add(session.getSessionId())) {
                invitations.put(session.getSessionId(), GameResponse.narrative(status(raid, session, now)));
            }
        }
        return invitations.isEmpty() ? null : () -> invitations.forEach(broadcaster::sendToSession);
    }

    private void scheduleNext(Defense previous, Instant now) {
        nextIndex = (nextIndex + 1) % activities.defenses().size();
        nextStart = now.plusSeconds(previous.cooldownSeconds());
    }

    private void finish(Raid raid, boolean won) {
        cleanup(raid);
        if (!won) {
            announce(raid.definition.failure());
            return;
        }

        // Take attendance before anyone can react to the victory announcement and walk away.
        var winners = raid.contributors.stream()
                .flatMap(name -> sessions.findPlayingByNameInRoom(name, raid.definition.roomId()).stream())
                .toList();
        announce(raid.definition.victory());
        for (GameSession session : winners) {
            sender.withSessionGuard(session.getSessionId(), () -> reward(session, raid.definition));
        }
    }

    private void reward(GameSession session, Defense definition) {
        Player player = session.getPlayer();
        var payout = definition.rewards();
        player.addGold(payout.gold());
        player.setReputation(player.getReputation() + payout.reputation());
        var gain = leveling.addExperience(player, payout.xp());
        cache.cache(session);
        String text = Messages.fmt("event.defended", "room", world.getRoom(definition.roomId()).getName(),
                "rewards", rewards(definition));
        if (payout.reputation() > 0) {
            text += "<br>" + activities.reputation().summary(player.getReputation()) + " <code>reputation</code>";
        }
        if (gain.leveledUp()) text += "<br>" + gain.levelUpMessage();
        broadcaster.sendToSession(session.getSessionId(), GameResponse.narrative(text)
                .withPlayerStats(player, leveling.getXpTables(), combat.isInCombat(session.getSessionId())));
    }

    private void cleanup(Raid raid) {
        for (String id : raid.spawned) {
            Npc npc = world.getNpcById(id);
            if (npc != null) {
                for (String sessionId : combat.sessionsTargeting(npc)) {
                    events.publishEvent(new StopCombatLoopEvent(sessionId));
                }
                world.removeNpcInstance(id);
            }
            combat.forgetInstance(id);
        }
    }

    private String notice(Raid raid, Instant now, String prompt) {
        Defense d = raid.definition;
        return Messages.fmt("event.notice", "name", d.name(), "call", d.call(),
                "directions", d.directions() == null ? "" : d.directions(),
                "time", countdown(now, raid.deadline), "remaining", Integer.toString(raid.remaining.size()),
                "defenders", raid.defenders.size() + "/" + d.capacity(), "rewards", rewards(d), "prompt", prompt);
    }

    private String rewards(Defense definition) {
        var payout = definition.rewards();
        String text = Messages.fmt("event.rewards", "xp", Integer.toString(payout.xp()),
                "gold", Integer.toString(payout.gold()));
        if (payout.reputation() > 0) {
            text += " · +" + payout.reputation() + " " + activities.reputation().name();
        }
        return text;
    }

    private static String countdown(Instant now, Instant deadline) {
        long seconds = Math.max(0, Duration.between(now, deadline).toSeconds());
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static String account(Player player) {
        return player.getName().toLowerCase(Locale.ROOT);
    }

    private void announce(String text) {
        broadcaster.broadcastToAll(GameResponse.narrative(text));
    }

    private static CommandResult message(String text) {
        return CommandResult.of(GameResponse.narrative(text));
    }

    private static CommandResult error(String text) {
        return CommandResult.of(GameResponse.error(text));
    }
}
