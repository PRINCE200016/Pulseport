package com.pulseport.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code pulseport.mail.*}. The API key comes only from the BREVO_API_KEY environment variable.
 *
 * @param logSensitiveContent whether LoggingEmailSender may print bodies that contain one-time
 *                            codes; true only in local development
 */
@ConfigurationProperties(prefix = "pulseport.mail")
public record MailProperties(
        MailProvider provider,
        String from,
        String fromName,
        boolean logSensitiveContent,
        Brevo brevo
) {
    public MailProperties {
        if (provider == null) provider = MailProvider.LOGGING;
        if (fromName == null || fromName.isBlank()) fromName = "PulsePort";
        if (brevo == null) brevo = new Brevo(null, null, null, null);
    }

    public record Brevo(String apiKey, String baseUrl, Duration connectTimeout, Duration readTimeout) {
        public Brevo {
            if (baseUrl == null || baseUrl.isBlank()) baseUrl = "https://api.brevo.com";
            if (connectTimeout == null) connectTimeout = Duration.ofSeconds(5);
            if (readTimeout == null) readTimeout = Duration.ofSeconds(10);
        }

        /** Keeps the key out of toString(), so it can never reach a log line by accident. */
        @Override
        public String toString() {
            return "Brevo[apiKey=" + (apiKey == null || apiKey.isBlank() ? "<missing>" : "<set>")
                    + ", baseUrl=" + baseUrl + ", connectTimeout=" + connectTimeout + ", readTimeout=" + readTimeout + "]";
        }
    }
}
