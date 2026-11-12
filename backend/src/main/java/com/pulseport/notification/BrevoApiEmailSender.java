package com.pulseport.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Sends email through the Brevo transactional email API over HTTPS (D21: Render's free tier blocks
 * outbound SMTP). POST {baseUrl}/v3/smtp/email with the {@code api-key} header.
 *
 * <ul>
 *   <li>Connect timeout 5s and read timeout 10s by default.</li>
 *   <li>One retry on a 5xx response, a timeout or a connection error; 4xx is not retried.</li>
 *   <li>Never logs the API key or the message body; recipients are masked in logs.</li>
 * </ul>
 */
@Slf4j
public class BrevoApiEmailSender implements EmailSender {

    static final String PATH = "/v3/smtp/email";
    static final int MAX_ATTEMPTS = 2;
    private static final Duration RETRY_DELAY = Duration.ofMillis(300);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient client;
    private final URI endpoint;
    private final String apiKey;
    private final String from;
    private final String fromName;
    private final Duration readTimeout;

    public BrevoApiEmailSender(MailProperties properties) {
        MailProperties.Brevo brevo = properties.brevo();
        this.client = HttpClient.newBuilder()
                .connectTimeout(brevo.connectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.endpoint = URI.create(brevo.baseUrl().replaceAll("/+$", "") + PATH);
        this.apiKey = brevo.apiKey();
        this.from = properties.from();
        this.fromName = properties.fromName();
        this.readTimeout = brevo.readTimeout();
    }

    @Override
    public void send(EmailMessage message) {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(readTimeout)
                .header("api-key", apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload(message)))
                .build();
        String recipient = mask(message.to());

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            boolean lastAttempt = attempt == MAX_ATTEMPTS;
            try {
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    log.info("Email '{}' accepted by Brevo for {} (attempt {})", message.subject(), recipient, attempt);
                    return;
                }
                String reason = "HTTP " + status + errorCode(response.body());
                if (status >= 500 && !lastAttempt) {
                    log.warn("Brevo returned {} for {}; retrying once", reason, recipient);
                    pause();
                    continue;
                }
                throw new EmailDeliveryException("Brevo did not accept the email to " + recipient + ": " + reason);
            } catch (HttpTimeoutException e) {
                if (lastAttempt) {
                    throw new EmailDeliveryException("Brevo timed out sending to " + recipient, e);
                }
                log.warn("Brevo timed out for {}; retrying once", recipient);
            } catch (IOException e) {
                if (lastAttempt) {
                    throw new EmailDeliveryException("Could not reach Brevo for " + recipient + ": "
                            + e.getClass().getSimpleName(), e);
                }
                log.warn("Could not reach Brevo for {} ({}); retrying once", recipient, e.getClass().getSimpleName());
                pause();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new EmailDeliveryException("Interrupted while sending email to " + recipient, e);
            }
        }
        throw new IllegalStateException("unreachable");
    }

    private String payload(EmailMessage message) {
        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("sender", Map.of("name", message.fromName() != null ? message.fromName() : fromName, "email", from));
            body.put("to", List.of(Map.of("email", message.to())));
            body.put("subject", message.subject());
            body.put("textContent", message.textBody());
            if (message.htmlBody() != null) {
                body.put("htmlContent", message.htmlBody());
            }
            if (!message.attachments().isEmpty()) {
                // Brevo takes attachments inline as base64 (at most 10 MB per email; welcome kits are far smaller)
                body.put("attachment", message.attachments().stream()
                        .map(a -> Map.of("name", a.fileName(), "content", java.util.Base64.getEncoder().encodeToString(a.content())))
                        .toList());
            }
            return JSON.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Brevo's machine-readable error code only (e.g. "unauthorized"), never the full response. */
    private static String errorCode(String body) {
        try {
            JsonNode code = JSON.readTree(body == null ? "" : body).get("code");
            return code == null ? "" : " (" + code.asText() + ")";
        } catch (IOException e) {
            return "";
        }
    }

    private static void pause() {
        try {
            Thread.sleep(RETRY_DELAY.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** "asha@example.com" becomes "a***@example.com". */
    public static String mask(String email) {
        if (email == null) {
            return "<none>";
        }
        int at = email.indexOf('@');
        return at <= 0 ? "***" : email.charAt(0) + "***" + email.substring(at);
    }
}
