package com.scott.tech.mud.mud_game.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

/** Let the game use its local rules when no OpenAI-compatible credentials are configured. */
public class AiEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (StringUtils.hasText(environment.getProperty("spring.ai.openai.api-key"))) {
            return;
        }

        // The starter creates each of these models by default, even if only chat is used.
        environment.getPropertySources().addLast(new MapPropertySource("offlineModelDefaults", new HashMap<>(Map.of(
                "spring.ai.model.embedding", "none",
                "spring.ai.model.image", "none",
                "spring.ai.model.audio.speech", "none",
                "spring.ai.model.audio.transcription", "none",
                "spring.ai.model.moderation", "none"
        ))));
        if (!StringUtils.hasText(environment.getProperty("spring.ai.openai.chat.api-key"))) {
            environment.getPropertySources().addLast(new MapPropertySource("offlineChatDefaults", new HashMap<>(Map.of(
                    "spring.ai.model.chat", "none",
                    "spring.ai.chat.client.enabled", false
            ))));
        }
    }
}
