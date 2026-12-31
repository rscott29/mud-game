package com.scott.tech.mud.mud_game.command.quest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scott.tech.mud.mud_game.command.core.CommandResult;
import com.scott.tech.mud.mud_game.command.registry.CommandCreator.CommandContext;
import com.scott.tech.mud.mud_game.command.registry.CommandDependencies;
import com.scott.tech.mud.mud_game.command.registry.CommandRegistry;
import com.scott.tech.mud.mud_game.command.shop.ShopService;
import com.scott.tech.mud.mud_game.command.talk.TalkService;
import com.scott.tech.mud.mud_game.command.talk.TalkValidator;
import com.scott.tech.mud.mud_game.config.ExperienceTableService;
import com.scott.tech.mud.mud_game.dto.GameResponse;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.model.SessionState;
import com.scott.tech.mud.mud_game.persistence.cache.PlayerStateCache;
import com.scott.tech.mud.mud_game.persistence.repository.NpcPositionRepository;
import com.scott.tech.mud.mud_game.persistence.service.InventoryService;
import com.scott.tech.mud.mud_game.quest.DefendObjectiveRuntimeService;
import com.scott.tech.mud.mud_game.quest.QuestLoader;
import com.scott.tech.mud.mud_game.quest.QuestService;
import com.scott.tech.mud.mud_game.service.LevelingService;
import com.scott.tech.mud.mud_game.session.GameSession;
import com.scott.tech.mud.mud_game.world.GameClock;
import com.scott.tech.mud.mud_game.world.WorldLoader;
import com.scott.tech.mud.mud_game.world.WorldService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BoardCommandTest {
    private final Player player = new Player("p1", "Scout", "town_hall");
    private final CommandDependencies deps = mock(CommandDependencies.class);
    private QuestService quests;
    private GameSession session;

    @BeforeEach
    void loadWorld() {
        setTime("2026-05-01T23:59:59Z");
        ObjectMapper mapper = new ObjectMapper();
        WorldService world = new WorldService(new WorldLoader(mapper), mock(NpcPositionRepository.class));
        world.loadWorld();
        quests = new QuestService(new QuestLoader(mapper), world, mock(DefendObjectiveRuntimeService.class));
        quests.init();
        session = new GameSession("s1", player, world);
        session.transition(SessionState.PLAYING);
        ExperienceTableService xp = new ExperienceTableService(mapper);
        TalkService talk = mock(TalkService.class);
        when(talk.buildDialogue(any(), any())).thenReturn("Greetings.");
        when(deps.talkService()).thenReturn(talk);
        when(deps.talkValidator()).thenReturn(new TalkValidator());
        when(deps.questService()).thenReturn(quests);
        when(deps.worldService()).thenReturn(world);
        when(deps.xpTables()).thenReturn(xp);
        when(deps.levelingService()).thenReturn(new LevelingService(xp, null, null));
        when(deps.shopService()).thenReturn(new ShopService(mock(InventoryService.class), mock(PlayerStateCache.class)));
    }

    private void setTime(String instant) {
        GameClock.setClock(Clock.fixed(Instant.parse(instant), ZoneOffset.ofHours(-7)));
    }

    @AfterEach
    void resetTime() {
        GameClock.setClock(null);
    }

    @Test
    void listsStableNoticesSeparatelyFromNpcOffers() {
        assertThat(text("hint")).contains("<code>board</code>");
        assertThat(text("noticeboard")).contains("[1] A Bed for the Night", "[2] A Fresh Lead",
                "[3] Forest Patrol", "Locked", "00:00 UTC", "12 XP", "10 gold").doesNotContain("board accept 3");
        assertThat(text("board read 2")).contains("8 gold", "board accept 2");
        assertThat(player.getQuestState().getActiveQuests()).isEmpty();
        assertThat(text("accept")).contains("Road Report");
        assertThat(text("accept")).contains("<code>board</code>");
        assertThat(text("board accept 1")).contains("Quest Started");
        assertThat(text("board")).contains("[2] A Fresh Lead", "Active").doesNotContain("board accept 1");
        assertThat(text("board accept 1")).contains("already on");
        assertThat(text("quest")).contains("Road Report", "Tavern Loft");
    }

    @Test
    void rejectsInvalidInputAndRemoteAccessIncludingTheMarketSign() {
        for (String cmd : List.of("board read", "board accept 0", "board accept -1", "board read 4",
                "board buy 1", "board accept 1 extra", "board read many", "board accept 999999999999")) {
            assertThat(run(cmd).getResponses().getFirst().type()).as(cmd).isEqualTo(GameResponse.Type.ERROR);
        }
        player.setCurrentRoomId("market");
        assertThat(text("board")).contains("Town Hall");
        assertThat(text("board accept 1")).contains("Town Hall");
        assertThat(player.getQuestState().getActiveQuests()).isEmpty();
    }

    @Test
    void dailyRewardsArePersonalAndResetAtUtcMidnightWithoutResettingStoryHistory() {
        player.getQuestState().restoreCompletedQuest("quest_road_report");
        for (int day = 1; day <= 2; day++) {
            assertThat(text("board accept 1")).contains("Quest Started");
            quests.onEnterRoom(player, "tavern_loft");
            assertThat(text("board read 1")).contains("Next step", "Innkeeper Mira");
            player.setCurrentRoomId("tavern");
            assertThat(text("talk mira")).contains("Quest Complete", "12", "10");
            assertThat(text("talk mira")).doesNotContain("Quest Complete");
            assertThat(player.getGold()).isEqualTo(10 * day);
            assertThat(player.getExperience()).isEqualTo(12 * day);
            player.setCurrentRoomId("town_hall");
            assertThat(text("board read 1")).contains("Completed today").doesNotContain("board accept 1");
            assertThat(text("board accept 1")).contains("00:00 UTC");
            if (day == 1) {
                Player other = new Player("p2", "Scout2", "town_hall");
                assertThat(quests.startQuest(other, "quest_daily_loft").success()).isTrue();
                setTime("2026-05-02T00:00:00Z");
                assertThat(player.getQuestState().isQuestCompleted("quest_daily_loft")).isTrue();
                assertThat(quests.startQuest(player, "quest_road_report").success()).isFalse();
            }
        }
        player.getQuestState().resetQuest("quest_daily_loft");
        assertThat(text("board accept 1")).contains("Quest Started");
    }

    @Test
    void deliveryConsumesPurchasedRopeAndRefreshesInventory() {
        player.setGold(8);
        assertThat(text("board accept 2")).contains("give rope to elsie");
        player.setCurrentRoomId("general_store");
        run("buy rope");
        assertThat(player.getGold()).isZero();
        player.setCurrentRoomId("stable");
        var result = run("give rope to elsie");
        assertThat(result.getResponses().getLast().inventory()).isEmpty();
        assertThat(player.getInventory()).isEmpty();
        assertThat(player.getExperience()).isEqualTo(15);
        assertThat(player.getGold()).isEqualTo(20);
    }

    @Test
    void gatedPatrolCarriesOverMidnightAndUsesTheDayOfCompletion() {
        assertThat(text("board accept 3")).contains("level 2");
        player.setLevel(2);
        assertThat(text("board read 3")).contains("Road Report");
        assertThat(text("board accept 3")).contains("Road Report");
        player.getQuestState().restoreCompletedQuest("quest_road_report");
        assertThat(text("board accept 3")).contains("Quest Started");
        assertThat(quests.onEnterRoom(player, "forest_edge")).isEmpty();
        quests.onEnterRoom(player, "abandoned_house");
        setTime("2026-05-02T00:00:00Z");
        assertThat(text("board accept 3")).contains("already on");
        assertThat(text("board read 3")).contains("Follow the tracks");
        quests.onEnterRoom(player, "forest_edge");
        assertThat(text("talk elin")).contains("Quest Complete");
        assertThat(text("board accept 3")).contains("00:00 UTC");
        assertThat(player.getGold()).isEqualTo(20);
    }

    private String text(String command) {
        return run(command).getResponses().stream().map(response -> response.message())
                .collect(Collectors.joining(" "));
    }

    private CommandResult run(String command) {
        List<String> words = List.of(command.split(" "));
        String name = words.getFirst();
        return CommandRegistry.getCreator(CommandRegistry.canonicalize(name)).orElseThrow()
                .create(new CommandContext(name, words.subList(1, words.size()), deps))
                .execute(session);
    }
}
