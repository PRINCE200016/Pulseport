package com.pulseport.buddy.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code pulseport.ai.*} (D35). The Gemini key comes only from GEMINI_API_KEY; without it every AI
 * call falls back to a template and startup still succeeds.
 *
 * @param memberDailyLimit upper bound on Buddy messages per member and day (the plan's limit applies
 *                         when it is lower)
 * @param globalDailyCap   AI calls per day across the platform, protecting the free quota
 */
@ConfigurationProperties(prefix = "pulseport.ai")
public record AiProperties(String apiKey, String model, String baseUrl, Duration timeout, int memberDailyLimit,
                           int maxMessageChars, int maxOutputTokens, int historyMessages, int globalDailyCap) {

    public AiProperties {
        if (model == null || model.isBlank()) model = "gemini-2.5-flash-lite";
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = "https://generativelanguage.googleapis.com";
        if (timeout == null) timeout = Duration.ofSeconds(10);
        if (memberDailyLimit <= 0) memberDailyLimit = 20;
        if (maxMessageChars <= 0) maxMessageChars = 1000;
        if (maxOutputTokens <= 0) maxOutputTokens = 300;
        if (historyMessages <= 0) historyMessages = 6;
        if (globalDailyCap <= 0) globalDailyCap = 1000;
    }

    public boolean hasKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** Keeps the key out of toString(), so it can never reach a log line by accident. */
    @Override
    public String toString() {
        return "AiProperties[apiKey=" + (hasKey() ? "<set>" : "<missing>") + ", model=" + model + ", timeout=" + timeout
                + ", memberDailyLimit=" + memberDailyLimit + ", globalDailyCap=" + globalDailyCap + "]";
    }
}
