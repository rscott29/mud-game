package com.scott.tech.mud.mud_game.ai;

import com.scott.tech.mud.mud_game.command.emote.EmotePerspectiveResolver;
import com.scott.tech.mud.mud_game.command.talk.TalkService;
import com.scott.tech.mud.mud_game.model.ModerationCategory;
import com.scott.tech.mud.mud_game.model.Npc;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.session.GameSession;
import com.scott.tech.mud.mud_game.world.WorldService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {"spring.ai.openai.api-key=", "spring.ai.openai.chat.api-key="})
class OfflineAiIntegrationTest {

    @Test
    void usesLocalRulesWithoutCreatingAnApiClient(@Autowired ApplicationContext context,
                                                  @Autowired AiIntentResolver intents,
                                                  @Autowired EmotePerspectiveResolver emotes,
                                                  @Autowired WorldService world) {
        assertThat(context.getBeansOfType(ChatClient.Builder.class)).isEmpty();
        var command = intents.resolve("look at lantern", world.getRoom("town_square"));
        assertThat(command.getCommand()).isEqualTo("look");
        assertThat(command.getArgs()).containsExactly("at", "lantern");
        assertThat(emotes.resolve("dance with joy").thirdPerson()).isEqualTo("dances with joy");
    }

    @Test
    void stillAppliesLocalModeration(@Autowired PlayerTextModerator moderator) {
        assertThat(moderator.review("hello there").allowed()).isTrue();
        var review = moderator.review("what the fuck");
        assertThat(review.allowed()).isFalse();
        assertThat(review.category()).isEqualTo(ModerationCategory.PROFANITY);
    }

    @Test
    void rendersLocalDialogueForSentientNpcs(@Autowired TalkService talk, @Autowired WorldService world) {
        var session = new GameSession("offline", new Player("p1", "Alice", "town_square"), world);
        Npc npc = mock(Npc.class);
        when(npc.isSentient()).thenReturn(true);
        when(npc.getName()).thenReturn("Mira");
        when(npc.getTalkTemplates()).thenReturn(List.of("{name} greets {player}."));

        assertThat(talk.buildDialogue(session, npc)).isEqualTo("Mira greets Alice.");
    }
}
