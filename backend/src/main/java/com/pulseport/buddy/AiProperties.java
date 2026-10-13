package com.pulseport.buddy;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code pulseport.ai.*} (D35). The Gemini key comes only from the GEMINI_API_KEY environment
 * variable; without it the app starts and Pulse Buddy answers with template fallbacks.
 *
 * @param memberDailyLimit   platform ceiling on messages per member per day; the plan's
 *                           ai_daily_limit_per_member applies when it is lower
 * @param globalDailyCap     successful AI chat calls per day across the platform (free quota);
 *                           when reached, members get the fallback, not an error
 * @param historyMessages    earlier chat messages sent with each request (spec 10.5)
 * @param retentionDays      chat messages older than this are deleted by the daily job (BR, spec 7.x)
 * @param thinkingBudget     Gemini thinking budget; 0 turns thinking off so the output tokens go to the
 *                           reply; null leaves the model default (for models without thinking)
 */
@ConfigurationProperties(prefix = "pulseport.ai")
public record AiProperties(
        String apiKey,
        String model,
        String baseUrl,
        Duration timeout,
        Integer maxOutputTokens,
        Integer thinkingBudget,
        Integer memberDailyLimit,
        Integer globalDailyCap,
        Integer historyMessages,
        Integer retentionDays
) {
    public AiProperties {
        if (model == null || model.isBlank()) model = "gemini-2.5-flash-lite";
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = "https://generativelanguage.googleapis.com";
        if (timeout == null) timeout = Duration.ofSeconds(25);
        if (maxOutputTokens == null) maxOutputTokens = 300;
        if (memberDailyLimit == null) memberDailyLimit = 20;
        if (globalDailyCap == null) globalDailyCap = 200;
        if (historyMessages == null) historyMessages = 6;
        if (retentionDays == null) retentionDays = 30;
    }

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** Keeps the key out of toString(), so it can never reach a log line by accident. */
    @Override
    public String toString() {
        return "AiProperties[apiKey=" + (configured() ? "<set>" : "<missing>") + ", model=" + model + ", baseUrl=" + baseUrl
                + ", timeout=" + timeout + ", maxOutputTokens=" + maxOutputTokens + ", memberDailyLimit=" + memberDailyLimit
                + ", globalDailyCap=" + globalDailyCap + ", historyMessages=" + historyMessages + ", retentionDays=" + retentionDays + "]";
    }
}
