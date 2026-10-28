package com.pulseport.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * Sends one Web Push message (D85): the payload encrypted for the browser (RFC 8291) and a VAPID
 * token (RFC 8292). 404 and 410 from the push service mean the subscription is gone. Endpoints and
 * keys are never logged.
 */
@Component
@Slf4j
class WebPushSender {

    static final int TTL_SECONDS = 24 * 3600;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final PushProperties properties;
    private final HttpClient client;
    private final Clock clock;

    WebPushSender(PushProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.client = HttpClient.newBuilder().connectTimeout(properties.timeout()).version(HttpClient.Version.HTTP_1_1).build();
    }

    PushMessage.Result send(PushSubscription subscription, PushMessage message) {
        try {
            byte[] payload = JSON.writeValueAsBytes(Map.of("title", message.title(), "body", message.body(), "type", message.type(),
                    "link", message.link()));
            byte[] body = WebPushCrypto.encrypt(payload, subscription.getP256dh(), subscription.getAuth());
            HttpRequest request = HttpRequest.newBuilder(URI.create(subscription.getToken()))
                    .timeout(properties.timeout())
                    .header("Authorization", WebPushCrypto.vapidAuthorization(subscription.getToken(), properties.vapidSubject(),
                            properties.vapidPublicKey(), properties.vapidPrivateKey(), Instant.now(clock)))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", String.valueOf(TTL_SECONDS))
                    .header("Urgency", "normal")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            int status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status >= 200 && status < 300) return PushMessage.Result.SENT;
            if (status == 404 || status == 410) return PushMessage.Result.GONE;
            log.warn("Web push to subscription {} was refused: HTTP {}", subscription.getId(), status);
            return PushMessage.Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PushMessage.Result.FAILED;
        } catch (Exception e) {
            log.warn("Web push to subscription {} failed: {}", subscription.getId(), e.getClass().getSimpleName());
            return PushMessage.Result.FAILED;
        }
    }
}
