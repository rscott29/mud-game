package com.scott.tech.mud.mud_game.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scott.tech.mud.mud_game.combat.CombatNarrator;
import com.scott.tech.mud.mud_game.combat.CombatService;
import com.scott.tech.mud.mud_game.combat.CombatState;
import com.scott.tech.mud.mud_game.combat.CombatStatsResolver;
import com.scott.tech.mud.mud_game.combat.PlayerCombatStats;
import com.scott.tech.mud.mud_game.combat.event.NpcDamaged;
import com.scott.tech.mud.mud_game.combat.event.StopCombatLoopEvent;
import com.scott.tech.mud.mud_game.config.CharacterClassStatsRegistry;
import com.scott.tech.mud.mud_game.config.ExperienceTableService;
import com.scott.tech.mud.mud_game.config.SkillTableService;
import com.scott.tech.mud.mud_game.dto.GameResponse;
import com.scott.tech.mud.mud_game.model.Npc;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.model.SessionState;
import com.scott.tech.mud.mud_game.persistence.cache.PlayerStateCache;
import com.scott.tech.mud.mud_game.persistence.repository.NpcPositionRepository;
import com.scott.tech.mud.mud_game.quest.ObjectiveEncounterRuntimeService;
import com.scott.tech.mud.mud_game.quest.QuestService;
import com.scott.tech.mud.mud_game.service.LevelingService;
import com.scott.tech.mud.mud_game.session.GameSession;
import com.scott.tech.mud.mud_game.session.GameSessionManager;
import com.scott.tech.mud.mud_game.websocket.WorldBroadcaster;
import com.scott.tech.mud.mud_game.websocket.WsMessageSender;
import com.scott.tech.mud.mud_game.world.WorldLoader;
import com.scott.tech.mud.mud_game.world.WorldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WorldEventServiceTest {
    private final Clock clock = mock(Clock.class);
    private final GameSessionManager sessions = new GameSessionManager();
    private final CombatState combat = new CombatState();
    private final WorldBroadcaster broadcaster = mock(WorldBroadcaster.class);
    private final PlayerStateCache cache = mock(PlayerStateCache.class);
    private final NpcPositionRepository positions = mock(NpcPositionRepository.class);
    private final WorldService world = new WorldService(new WorldLoader(new ObjectMapper()), positions);
    private final List<Object> events = new ArrayList<>();
    private WorldEventService raid;
    private CombatService attacks;
    private GameSession alice;

    @BeforeEach
    void setup() {
        world.loadWorld();
        clearInvocations(positions);
        when(clock.instant()).thenReturn(Instant.EPOCH);
        var leveling = new LevelingService(mock(ExperienceTableService.class),
                mock(CharacterClassStatsRegistry.class), mock(SkillTableService.class));
        var sender = new WsMessageSender(new ObjectMapper(), sessions, null);
        raid = new WorldEventService(world, sessions, broadcaster, sender, combat, events::add,
                leveling, cache, clock);
        var stats = mock(CombatStatsResolver.class);
        when(stats.resolve(any(Player.class))).thenReturn(new PlayerCombatStats(5, 5, 100, 0, 1, 0, "hit", "common"));
        attacks = new CombatService(combat, stats, new CombatNarrator(), mock(QuestService.class),
                mock(ObjectiveEncounterRuntimeService.class), world, event -> raid.onDamage((NpcDamaged) event));
        alice = connect("Alice");
    }

    private GameSession connect(String name) {
        GameSession session = new GameSession(name, new Player(name, name, "gate"), world);
        session.transition(SessionState.PLAYING);
        sessions.register(session);
        return session;
    }

    private String command(GameSession session, String action) {
        return raid.command(session, action).getResponses().getFirst().message();
    }

    private List<Npc> raiders() {
        return world.getRoom("gate").getNpcs().stream()
                .filter(npc -> npc.matchesKeyword("raider")).toList();
    }

    private void advance(long seconds) {
        when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(seconds));
        raid.tick();
    }

    private void start() {
        raid.tick();
        assertThat(command(alice, "")).contains("1:00");
        advance(60);
        assertThat(raiders()).hasSize(3);
        assertThat(command(alice, "status")).contains("8:00", "0/5", "event join");
    }

    private void defeat(GameSession session, Npc target) {
        var encounter = combat.engage(session.getSessionId(), target, "gate");
        attacks.executePlayerUtterance(session, encounter, 100, null, damage -> "hit", damage -> "hit");
    }

    @Test
    void rewardsBothPhysicalAndMagicContributorsOnlyOnceAfterTheLastDefeat() {
        var bob = connect("Bob");
        var observer = connect("Observer");
        start();
        assertThat(command(alice, "join")).contains("1/5", "attack raider");
        assertThat(command(alice, "join")).contains("1/5");
        command(bob, "join");
        command(observer, "join");
        var targets = raiders();
        var encounter = combat.engage("Alice", targets.getFirst(), "gate");
        attacks.executePlayerAttack(alice, encounter);
        raid.onDamage(new NpcDamaged(observer, "unrelated", true));
        defeat(bob, targets.getFirst());
        assertThat(command(alice, "")).contains("Enemies left: 2", "Hit credited");
        defeat(bob, targets.get(1));
        raid.tick();
        verifyNoInteractions(cache);
        defeat(bob, targets.getLast());
        raid.tick();
        raid.tick();

        for (var defender : List.of(alice, bob)) {
            assertThat(defender.getPlayer().getReputation()).isEqualTo(25);
            assertThat(defender.getPlayer().getExperience()).isEqualTo(50);
            assertThat(defender.getPlayer().getGold()).isEqualTo(30);
            verify(cache).cache(defender);
        }
        assertThat(observer.getPlayer().getReputation()).isZero();
        assertThat(raiders()).isEmpty();
        assertThat(combat.getEncounterForNpcId(targets.getFirst().getId())).isEmpty();
        verifyNoInteractions(positions);
        assertThat(command(alice, "")).contains("20:00");
    }

    @Test
    void aLateArrivalGetsOneInvitationWithTheCurrentCountdown() {
        start();
        command(alice, "join");
        connect("Bob");
        advance(90);
        advance(91);
        verify(broadcaster).sendToSession(eq("Bob"), argThat(response ->
                response.message().contains("7:30") && response.message().contains("1/5")
                        && response.message().contains("event join")));
        verify(broadcaster, never()).sendToSession(eq("Alice"), any());
    }

    @Test
    void exactDeadlineEndsCombatAndDoesNotCreditLateKills() {
        start();
        command(alice, "join");
        var targets = raiders();
        defeat(alice, targets.getFirst());
        defeat(alice, targets.get(1));
        combat.engage("Alice", targets.getLast(), "gate");
        advance(480);
        advance(481);
        verify(broadcaster).broadcastToAll(argThat(message -> message.message().contains("One minute left")));
        when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(540));
        raid.onDamage(new NpcDamaged(alice, targets.getLast().getId(), true));
        raid.tick();

        assertThat(events).containsExactly(new StopCombatLoopEvent("Alice"));
        assertThat(combat.isInCombat("Alice")).isFalse();
        assertThat(raiders()).isEmpty();
        assertThat(world.getNpcById("npc_gatewarden_holt")).isNotNull();
        verifyNoInteractions(cache, positions);
        verify(broadcaster).broadcastToAll(argThat(message -> message.message().contains("Defense failed")));
        advance(1740);
        assertThat(raiders()).hasSize(3);
        assertThat(command(alice, "status")).contains("0/5");
    }

    @Test
    void capsEnrollmentAndReleasesDisconnectedOrWithdrawnPlaces() {
        start();
        for (int i = 1; i <= 5; i++) command(connect("Other" + i), "join");
        assertThat(command(alice, "join")).contains("taken");
        sessions.remove("Other1");
        assertThat(command(alice, "join")).contains("5/5");
        assertThat(command(alice, "leave")).contains("forfeited");
        assertThat(command(alice, "leave")).contains("haven't joined");
        assertThat(command(alice, "")).contains("4/5");
    }

    @Test
    void leavingTheGateOrWithdrawingForfeitsCredit() {
        start();
        var bob = connect("Bob");
        command(alice, "join");
        command(bob, "join");
        var targets = raiders();
        defeat(alice, targets.getFirst());
        alice.getPlayer().setCurrentRoomId("barracks");
        defeat(bob, targets.get(1));
        command(bob, "leave");
        defeat(bob, targets.getLast());
        raid.tick();
        verifyNoInteractions(cache);
    }

    @Test
    void onlyGodsCanStartEarlyAndThereIsNoRaidOnAnEmptyServer() {
        sessions.remove("Alice");
        raid.tick();
        advance(120);
        assertThat(raiders()).isEmpty();
        sessions.register(alice);
        assertThat(raid.command(alice, "start").getResponses().getFirst().type()).isEqualTo(GameResponse.Type.ERROR);
        alice.getPlayer().setGod(true);
        command(alice, "start");
        raid.tick();
        assertThat(command(alice, "start")).contains("already");
        assertThat(raiders()).hasSize(3);
    }
}
