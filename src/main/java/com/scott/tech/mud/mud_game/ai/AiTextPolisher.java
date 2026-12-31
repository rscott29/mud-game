package com.scott.tech.mud.mud_game.ai;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.scott.tech.mud.mud_game.config.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Lightly polishes short in-game flavor text while preserving placeholders.
 *
 * <p>The goal is not to invent new meaning, only to smooth awkward phrasing
 * and give short narrative lines a little more texture. If the model returns
 * anything unsafe or unusable, the original text is kept unchanged.</p>
 */
@Service
public class AiTextPolisher {

    static final Pattern PLACEHOLDER_TOKEN =
            Pattern.compile("\\{[a-zA-Z][a-zA-Z0-9_]*}|<<[A-Z_]+>>");

    private static final Logger log = LoggerFactory.getLogger(AiTextPolisher.class);
    private static final @NonNull String SYSTEM_PROMPT =
            Messages.loadPrompt("prompts/ai-text-polisher-system.txt");

    private final @Nullable ChatClient chatClient;

    /**
     * Bounded LRU cache; entries expire 1h after write to keep memory and staleness in check.
     */
    private final Cache<CacheKey, String> cache = Caffeine.newBuilder()
            .maximumSize(1000)
            .expireAfterWrite(Duration.ofHours(1))
            .build();
    /**
     * Trips after 5 consecutive AI failures, stays open for 30s. While open,
     * polishing returns the original text immediately rather than waiting on a doomed call.
     */
    private final AiCircuitBreaker breaker = new AiCircuitBreaker(5, java.time.Duration.ofSeconds(30));

    @Autowired
    public AiTextPolisher(@Nullable ChatClient.Builder builder) {
        this(builder == null ? null : builder.build());
    }

    AiTextPolisher(@Nullable ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public static AiTextPolisher noOp() {
        return new AiTextPolisher((ChatClient) null);
    }

    public String polish(String text, Style style) {
        return polish(text, style, Tone.DEFAULT);
    }

    public String polish(String text, Style style, Tone tone) {
        String normalized = normalizeInput(text);
        Tone resolvedTone = tone == null ? Tone.DEFAULT : tone;
        if (normalized.isEmpty() || style == null || chatClient == null) {
            return normalized;
        }

        return cache.get(new CacheKey(style, resolvedTone, normalized), key -> resolve(chatClient, key));
    }

    private String resolve(ChatClient client, CacheKey key) {
        if (!breaker.allowRequest()) {
            log.debug("AI text polish circuit open; returning original text for style={} tone={}",
                    key.style(), key.tone());
            return key.text();
        }
        try {
            String candidate = client.prompt()
                    .system(Messages.fmtTemplate(SYSTEM_PROMPT, "worldStyle", Messages.get("world.style")))
                    .user(buildUserMessage(key.style(), key.tone(), key.text()))
                    .call()
                    .content();

            String normalizedCandidate = normalizeOutput(candidate);
            if (isUsable(normalizedCandidate, key.text())) {
                breaker.recordSuccess();
                return normalizedCandidate;
            }

            log.debug("AI text polish unusable for style={} tone={} text='{}'",
                    key.style(), key.tone(), key.text());
        } catch (Exception e) {
            breaker.recordFailure();
            log.debug("AI text polish failed for style={} tone={} text='{}': {}",
                    key.style(), key.tone(), key.text(), e.getMessage());
        }

        return key.text();
    }

    private static @NonNull String buildUserMessage(Style style, Tone tone, String text) {
        return "Style guidance: " + style.promptHint() + "\n"
                + "Tone guidance: " + tone.promptHint() + "\n"
                + "Original text: " + text;
    }

    private static boolean isUsable(String candidate, String input) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }

        if (candidate.length() > Math.max(input.length() * 2, input.length() + 80)) {
            return false;
        }

        Set<String> inputTokens = extractTokens(input);
        Set<String> candidateTokens = extractTokens(candidate);
        if (!candidateTokens.equals(inputTokens)) {
            return false;
        }

        for (String token : inputTokens) {
            if (countOccurrences(input, token) != countOccurrences(candidate, token)) {
                return false;
            }
        }

        return true;
    }

    private static Set<String> extractTokens(String text) {
        return PLACEHOLDER_TOKEN.matcher(text)
                .results()
                .map(match -> match.group())
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private static String normalizeInput(String text) {
        return text == null ? "" : text.trim();
    }

    private static String normalizeOutput(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int fromIndex = 0;
        while (fromIndex >= 0) {
            int next = text.indexOf(token, fromIndex);
            if (next < 0) {
                return count;
            }
            count++;
            fromIndex = next + token.length();
        }
        return count;
    }

    private record CacheKey(Style style, Tone tone, String text) {}

    public enum Style {
        NPC_DIALOGUE("Polish short NPC or companion dialogue into natural, in-world phrasing."),
        AMBIENT_EVENT("Polish atmospheric room prose into concise, evocative environmental narration."),
        ROOM_EVENT("Polish short movement or interaction narration into clean, flavorful room-event prose.");

        private final String promptHint;

        Style(String promptHint) {
            this.promptHint = promptHint;
        }

        String promptHint() {
            return promptHint;
        }
    }

    public enum Tone {
        DEFAULT("Preserve the original tone unless the line already suggests something stronger."),
        PLAYFUL("Lean lightly funny, playful, and charming when it suits the line, without turning it into a gag.");

        private final String promptHint;

        Tone(String promptHint) {
            this.promptHint = promptHint;
        }

        String promptHint() {
            return promptHint;
        }
    }
}
