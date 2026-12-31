package com.scott.tech.mud.mud_game.config;

import com.scott.tech.mud.mud_game.websocket.GameWebSocketHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import java.util.List;
import java.util.Objects;

/**
 * Registers the WebSocket endpoint at {@code ws://host/game}.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final @NonNull GameWebSocketHandler handler;
    private final @NonNull String[] allowedOriginPatterns;

    public WebSocketConfig(GameWebSocketHandler handler,
                           @Value("${app.websocket.allowed-origin-patterns:}") List<String> allowedOriginPatterns) {
        this.handler = Objects.requireNonNull(handler);
        this.allowedOriginPatterns = Objects.requireNonNull(allowedOriginPatterns.stream()
                .map(value -> value.trim())
                .filter(value -> !value.isEmpty())
                .distinct()
                .toArray(String[]::new));
    }

    @Override
    public void registerWebSocketHandlers(@NonNull WebSocketHandlerRegistry registry) {
        var registration = registry.addHandler(handler, "/game");
        if (allowedOriginPatterns.length > 0) {
            registration.setAllowedOriginPatterns(allowedOriginPatterns);
        }
    }
}
