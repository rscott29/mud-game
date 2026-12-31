package com.scott.tech.mud.mud_game.command.talk;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scott.tech.mud.mud_game.ai.AiTextPolisher;
import com.scott.tech.mud.mud_game.model.Npc;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.session.GameSession;
import com.scott.tech.mud.mud_game.world.WorldLoader;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;

import java.util.List;

import static com.scott.tech.mud.mud_game.support.MockSupport.mockArg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TalkServiceTest {

    @Test
    void holtRemembersDefendersAndQuotesTheirCurrentStanding() throws Exception {
        Player player = new Player("hero", "Alice", "gate");
        var session = mock(GameSession.class);
        var activities = new WorldLoader(new ObjectMapper()).load().activities();
        when(session.reputationRules()).thenReturn(activities.reputation());
        when(session.getPlayer()).thenReturn(player);
        Npc holt = mock(Npc.class);
        when(holt.getId()).thenReturn("npc_gatewarden_holt");
        when(holt.getTalkTemplates()).thenReturn(List.of("Quiet roads today."));
        var talk = new TalkService(mock(ChatClient.class));
        assertThat(talk.buildDialogue(session, holt)).isEqualTo("Quiet roads today.");
        player.setReputation(25);
        assertThat(talk.buildDialogue(session, holt)).contains("recognizes you", "75 more");
        player.setReputation(125);
        assertThat(talk.buildDialogue(session, holt)).contains("Friendly (+125)", "Merchant discount: 5%");
    }

    @Test
    void nonSentientDialogueRunsThroughTextPolisherBeforePlaceholderReplacement() {
        ChatClient chatClient = mock(ChatClient.class);
        AiTextPolisher textPolisher = mock(AiTextPolisher.class);
        when(textPolisher.polish(
                "{pronounSubjectCap} studies {player} with {pronounPossessive} bright eyes.",
                AiTextPolisher.Style.NPC_DIALOGUE,
                AiTextPolisher.Tone.DEFAULT
        ))
                .thenReturn("With a thoughtful tilt of the head, {pronounSubject} studies {player}.");

        Player player = mock(Player.class);
        when(player.getName()).thenReturn("Hero");

        GameSession session = mock(GameSession.class);
        when(session.getPlayer()).thenReturn(player);

        Npc npc = new Npc(
                "obi",
                "Obi",
                "A watchful dog.",
                List.of("obi"),
                "it",
                "its",
                0,
                0,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                false,
                List.of("{pronounSubjectCap} studies {player} with {pronounPossessive} bright eyes."),
                null,
                false,
                false,
                0,
                0,
                0,
                0,
                true
        );

        TalkService service = new TalkService(chatClient, textPolisher);
        String result = service.buildDialogue(session, npc);

        assertThat(result).isEqualTo("With a thoughtful tilt of the head, it studies Hero.");
        verify(textPolisher).polish(
                "{pronounSubjectCap} studies {player} with {pronounPossessive} bright eyes.",
                AiTextPolisher.Style.NPC_DIALOGUE,
                AiTextPolisher.Tone.DEFAULT
        );
    }

    @Test
    void humorousNonSentientDialogueUsesPlayfulTone() {
        ChatClient chatClient = mock(ChatClient.class);
        AiTextPolisher textPolisher = mock(AiTextPolisher.class);
        when(textPolisher.polish(
                "{name} lets out a bark.",
                AiTextPolisher.Style.NPC_DIALOGUE,
                AiTextPolisher.Tone.PLAYFUL
        ))
                .thenReturn("{name} lets out a bark that sounds suspiciously self-satisfied.");

        Player player = mock(Player.class);
        when(player.getName()).thenReturn("Hero");

        GameSession session = mock(GameSession.class);
        when(session.getPlayer()).thenReturn(player);

        Npc npc = new Npc(
                "obi",
                "Obi",
                "A watchful dog.",
                List.of("obi"),
                "he",
                "his",
                0,
                0,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                false,
                List.of("{name} lets out a bark."),
                null,
                true,
                false,
                false,
                0,
                0,
                0,
                0,
                true
        );

        TalkService service = new TalkService(chatClient, textPolisher);
        String result = service.buildDialogue(session, npc);

        assertThat(result).isEqualTo("Obi lets out a bark that sounds suspiciously self-satisfied.");
        verify(textPolisher).polish(
                "{name} lets out a bark.",
                AiTextPolisher.Style.NPC_DIALOGUE,
                AiTextPolisher.Tone.PLAYFUL
        );
    }

    @Test
    void humorousSentientDialogueAddsToneHintToPrompt() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class, RETURNS_SELF);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        AiTextPolisher textPolisher = mock(AiTextPolisher.class);

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn("Naturally. I would never miss a chance for a good line.");

        Player player = mock(Player.class);
        when(player.getName()).thenReturn("Hero");

        GameSession session = mock(GameSession.class);
        when(session.getPlayer()).thenReturn(player);

        Npc npc = new Npc(
                "keeper",
                "Keeper",
                "A dry-witted guardian.",
                List.of("keeper"),
                "he",
                "his",
                0,
                0,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                true,
                List.of(),
                "Dry, watchful, and fond of sly humor.",
                true,
                false,
                false,
                0,
                0,
                0,
                0,
                true
        );

        TalkService service = new TalkService(chatClient, textPolisher);
        String result = service.buildDialogue(session, npc);

        assertThat(result).startsWith("Keeper: ");

        ArgumentCaptor<String> systemPrompt = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).system(mockArg(systemPrompt.capture()));
        assertThat(systemPrompt.getValue()).contains("Tone: Lightly funny, playful, and charming when appropriate.");
    }
}
