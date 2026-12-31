package com.scott.tech.mud.mud_game;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class MudGameApplicationTests {

	@Test
	void createsChatClientWhenKeyIsConfigured(@Autowired ChatClient.Builder builder) {
		assertThat(builder.build()).isNotNull();
	}

}
