package com.pulseport.buddy;

import java.util.List;

/**
 * The AI provider behind Pulse Buddy (D35). Read-only: plain text in, text out, no tool calling.
 * Tests always replace it with a fake; the real implementation is {@link GeminiAiClient}.
 */
public interface AiClient {

    /**
     * @throws AiUnavailableException when the provider is not configured, refuses (429, 5xx, blocked)
     *                                or times out; callers answer with a template fallback
     */
    AiReply generate(AiRequest request);

    /** One earlier chat message; fromMember false means the buddy wrote it. */
    record Turn(boolean fromMember, String text) {}

    /**
     * @param json            ask the model for a JSON object only
     * @param maxOutputTokens this request's output limit, or null for the configured one (D97)
     */
    record AiRequest(String systemPrompt, List<Turn> history, String userMessage, boolean json, Integer maxOutputTokens) {

        public AiRequest(String systemPrompt, List<Turn> history, String userMessage, boolean json) {
            this(systemPrompt, history, userMessage, json, null);
        }
    }

    /** @param tokensUsed total tokens reported by the provider, 0 when unknown */
    record AiReply(String text, int tokensUsed) {}

    class AiUnavailableException extends RuntimeException {
        public AiUnavailableException(String message) {
            super(message);
        }

        public AiUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
