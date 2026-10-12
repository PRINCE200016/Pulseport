package com.pulseport.buddy.ai;

import java.util.List;

/**
 * A text-generation model behind one call (D35). Read-only by design: no tools or function calling.
 * Implementations throw {@link AiUnavailableException} on any failure (no key, timeout, 429, 5xx,
 * blocked or empty answer); callers then fall back to a template.
 */
public interface AiClient {

    AiReply generate(AiRequest request);

    enum Role { USER, MODEL }

    /** One earlier message of the conversation; the newest user message is the last turn. */
    record Turn(Role role, String text) {}

    /**
     * @param systemInstruction fixed guardrails plus the anonymised member context (trusted, built by the backend)
     * @param turns             conversation; user text always travels in its own content part (untrusted)
     */
    record AiRequest(String systemInstruction, List<Turn> turns, int maxOutputTokens, boolean json) {}

    record AiReply(String text, int tokensUsed) {}

    class AiUnavailableException extends RuntimeException {
        public AiUnavailableException(String reason) {
            super(reason);
        }
    }
}
