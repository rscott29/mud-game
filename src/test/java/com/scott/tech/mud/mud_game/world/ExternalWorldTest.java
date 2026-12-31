package com.scott.tech.mud.mud_game.world;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scott.tech.mud.mud_game.combat.CombatState;
import com.scott.tech.mud.mud_game.combat.event.NpcDamaged;
import com.scott.tech.mud.mud_game.command.quest.BoardCommand;
import com.scott.tech.mud.mud_game.command.talk.TalkService;
import com.scott.tech.mud.mud_game.config.AuthUiRegistry;
import com.scott.tech.mud.mud_game.config.ExperienceTableService;
import com.scott.tech.mud.mud_game.config.GlobalSettingsRegistry;
import com.scott.tech.mud.mud_game.config.Messages;
import com.scott.tech.mud.mud_game.config.WorldFiles;
import com.scott.tech.mud.mud_game.event.WorldEventService;
import com.scott.tech.mud.mud_game.exception.WorldLoadException;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.model.SessionState;
import com.scott.tech.mud.mud_game.persistence.cache.PlayerStateCache;
import com.scott.tech.mud.mud_game.persistence.repository.NpcPositionRepository;
import com.scott.tech.mud.mud_game.quest.DefendObjectiveRuntimeService;
import com.scott.tech.mud.mud_game.quest.QuestLoader;
import com.scott.tech.mud.mud_game.quest.QuestService;
import com.scott.tech.mud.mud_game.service.LevelingService;
import com.scott.tech.mud.mud_game.session.GameSession;
import com.scott.tech.mud.mud_game.session.GameSessionManager;
import com.scott.tech.mud.mud_game.websocket.WorldBroadcaster;
import com.scott.tech.mud.mud_game.websocket.WsMessageSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Isolated("Switches the process-wide world directory and message catalog")
class ExternalWorldTest {
    @TempDir Path directory;
    private final ObjectMapper mapper = new ObjectMapper();
    private final String original = System.getProperty("mud.world.dir");
    private final WorldService world = new WorldService(new WorldLoader(mapper), mock(NpcPositionRepository.class));
    private final GameSessionManager sessions = new GameSessionManager();
    private final Player player = new Player("1", "Sam", "dock");
    private final GameSession session = new GameSession("pilot", player, world);
    private final WorldBroadcaster broadcaster = mock(WorldBroadcaster.class);
    private final Clock clock = mock(Clock.class);

    @BeforeEach
    void selectWorld() throws IOException {
        try (var files = Files.list(Path.of("examples/relay-station"))) {
            for (var file : files.toList()) Files.copy(file, directory.resolve(file.getFileName()));
        }
        System.setProperty("mud.world.dir", directory.toString());
        new Messages(mapper);
        session.transition(SessionState.PLAYING);
        sessions.register(session);
        when(clock.instant()).thenReturn(Instant.EPOCH);
    }

    @AfterEach
    void restoreWorld() {
        if (original == null) System.clearProperty("mud.world.dir");
        else System.setProperty("mud.world.dir", original);
        new Messages(mapper);
    }

    private WorldEventService loadEvents() {
        world.loadWorld();
        var leveling = new LevelingService(mock(ExperienceTableService.class), null, null);
        return new WorldEventService(world, sessions, broadcaster, new WsMessageSender(mapper, sessions, null),
                new CombatState(), event -> {}, leveling, mock(PlayerStateCache.class), clock);
    }

    @Test
    void externalWorldControlsLocationsQuestsAndPresentation() {
        world.loadWorld();
        assertThat(world.getStartRoomId()).isEqualTo("dock");
        assertThat(world.getRoom("gate")).isNull();
        assertThat(world.getNpcById("npc_gatewarden_holt")).isNull();
        assertThat(new AuthUiRegistry(mapper).banner()).isEqualTo("RELAY STATION");
        assertThat(new GlobalSettingsRegistry(mapper).settings().title()).isEqualTo("Relay Station");
        assertThat(Messages.get("onboarding.first_arrival.intro")).contains("transport");
        var defense = mock(DefendObjectiveRuntimeService.class);
        var quests = new QuestService(new QuestLoader(mapper), world, defense);
        quests.init();
        var board = new BoardCommand(List.of(), quests, defense);
        assertThat(board.execute(session).getResponses().getFirst().message())
                .contains("Dock Seven", "Dispatch Terminal", "Check the Manifest").doesNotContain("Daily", "Town Hall");
        player.setCurrentRoomId("bay");
        assertThat(board.execute(session).getResponses().getFirst().message()).contains("Check dispatch");
    }

    @Test
    void rotatingEventsUsePersonalRewardsGreetingsAndDiscountsFromTheSelectedWorld() {
        var events = loadEvents();
        events.tick();
        assertThat(events.command(session, "").getResponses().getFirst().message()).contains("Runaway loader", "0:03");
        when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(3));
        events.tick();
        player.setCurrentRoomId("bay");
        assertThat(events.command(session, "join").getResponses().getFirst().message())
                .contains("1:30", "1/2", "attack drone", "8 Crew trust");
        var drone = world.getRoom("bay").getNpcs().getFirst();
        events.onDamage(new NpcDamaged(session, drone.getId(), true));
        events.tick();
        assertThat(player.getGold()).isEqualTo(12);
        assertThat(player.getExperience()).isEqualTo(7);
        assertThat(player.getReputation()).isEqualTo(8);
        assertThat(events.command(session, "").getResponses().getFirst().message()).contains("Dock lockdown", "0:10");
        player.setCurrentRoomId("dock");
        assertThat(session.currentShop().getListings().getFirst().price()).isEqualTo(8);
        assertThat(session.reputationRules().discount(8, "stranger")).isZero();
        var talk = new TalkService(null, null);
        assertThat(talk.buildDialogue(session, world.getNpcById("chief"))).contains("saving the cargo, Sam", "Crew (+8)");
        player.setReputation(31);
        assertThat(talk.buildDialogue(session, world.getNpcById("chief"))).contains("Welcome aboard, officer", "25%");
        when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(13));
        events.tick();
        assertThat(world.getRoom("dock").getNpcs()).filteredOn(npc -> npc.matchesKeyword("drone")).hasSize(2);
    }

    @Test
    void omittingActivitiesDoesNotImportBundledEventsOrReputation() throws IOException {
        Files.delete(directory.resolve("activities.json"));
        var events = loadEvents();
        session.getPlayer().setGod(true);
        events.tick();
        assertThat(events.command(session, "start").getResponses().getFirst().message()).contains("No world events");
        assertThat(session.reputationRules()).isNull();
        player.setReputation(800);
        assertThat(session.currentShop().getListings().getFirst().price()).isEqualTo(10);
        verifyNoInteractions(broadcaster);
    }

    @Test
    void rejectsBrokenReferencesBeforeStarting() throws IOException {
        var file = directory.resolve("activities.json");
        String json = Files.readString(file);
        Files.writeString(file, json.replace("\"bay\"", "\"unknown\""));
        assertThatThrownBy(world::loadWorld).isInstanceOf(WorldLoadException.class)
                .hasMessageContaining("activities.json").hasMessageContaining("roomId").hasMessageContaining("unknown");
        Files.writeString(file, json.replace("\"drone\"", "\"drone;quit\""));
        assertThatThrownBy(world::loadWorld).hasMessageContaining("attackKeyword");
        Files.writeString(file, json.replace("\"discountPercent\": 20", "\"discountPercent\": 150"));
        assertThatThrownBy(world::loadWorld).hasMessageContaining("discountPercent");
    }

    @Test
    void missingCoreFilesAndOutsideAssetsCannotFallBackToTheBundledWorld() throws IOException {
        Files.delete(directory.resolve("npcs.json"));
        assertThatThrownBy(world::loadWorld).isInstanceOf(WorldLoadException.class).hasRootCauseInstanceOf(IOException.class);
        assertThatThrownBy(() -> WorldFiles.resource("world/../application.properties")).isInstanceOf(IOException.class);
    }
}
