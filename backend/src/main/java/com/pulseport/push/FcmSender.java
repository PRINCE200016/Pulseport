package com.pulseport.push;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sends one message to the Android app through FCM HTTP v1 (D85) without the Google SDK: the
 * service-account JWT is signed with RS256 by the JDK and exchanged for an access token, which is
 * cached until five minutes before it expires. UNREGISTERED (404) and INVALID_ARGUMENT (400) mean the
 * token is no longer valid. Tokens, the key and the access token are never logged.
 */
@Component
@Slf4j
class FcmSender {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final PushProperties properties;
    private final Clock clock;
    private final HttpClient client;
    private ServiceAccount account;
    private String accessToken;
    private Instant accessTokenExpiry = Instant.EPOCH;

    private record ServiceAccount(String clientEmail, PrivateKey key, String tokenUri, String projectId) {}

    FcmSender(PushProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.client = HttpClient.newBuilder().connectTimeout(properties.timeout()).version(HttpClient.Version.HTTP_1_1).build();
    }

    PushMessage.Result send(PushSubscription subscription, PushMessage message) {
        try {
            ServiceAccount sa = account();
            Map<String, String> data = new LinkedHashMap<>();
            data.put("title", message.title());
            data.put("body", message.body());
            data.put("type", message.type());
            data.put("link", message.link());
            Map<String, Object> body = Map.of("message", Map.of(
                    "token", subscription.getToken(),
                    "notification", Map.of("title", message.title(), "body", message.body()),
                    "data", data,
                    "android", Map.of("priority", "HIGH")));
            HttpRequest request = HttpRequest.newBuilder(URI.create(properties.fcmBaseUrl().replaceAll("/+$", "")
                            + "/v1/projects/" + sa.projectId() + "/messages:send"))
                    .timeout(properties.timeout())
                    .header("Authorization", "Bearer " + accessToken(sa))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body)))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) return PushMessage.Result.SENT;
            String text = response.body() == null ? "" : response.body();
            if (status == 404 || text.contains("UNREGISTERED") || (status == 400 && text.contains("INVALID_ARGUMENT"))) {
                return PushMessage.Result.GONE;
            }
            if (status == 401) {
                synchronized (this) {
                    accessToken = null;
                }
            }
            log.warn("FCM push to subscription {} was refused: HTTP {}", subscription.getId(), status);
            return PushMessage.Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PushMessage.Result.FAILED;
        } catch (Exception e) {
            log.warn("FCM push to subscription {} failed: {}", subscription.getId(), e.getClass().getSimpleName());
            return PushMessage.Result.FAILED;
        }
    }

    private synchronized String accessToken(ServiceAccount sa) throws Exception {
        Instant now = Instant.now(clock);
        if (accessToken != null && now.isBefore(accessTokenExpiry.minusSeconds(300))) return accessToken;
        String header = b64("{\"alg\":\"RS256\",\"typ\":\"JWT\"}");
        String claims = b64(JSON.writeValueAsString(Map.of("iss", sa.clientEmail(), "scope", SCOPE, "aud", sa.tokenUri(),
                "iat", now.getEpochSecond(), "exp", now.getEpochSecond() + 3600)));
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(sa.key());
        signer.update((header + "." + claims).getBytes(StandardCharsets.US_ASCII));
        String assertion = header + "." + claims + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + assertion;
        HttpResponse<String> response = client.send(HttpRequest.newBuilder(URI.create(sa.tokenUri()))
                .timeout(properties.timeout())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IllegalStateException("FCM token exchange returned HTTP " + response.statusCode());
        JsonNode token = JSON.readTree(response.body());
        accessToken = token.path("access_token").asText(null);
        if (accessToken == null) throw new IllegalStateException("FCM token exchange returned no access token");
        accessTokenExpiry = now.plusSeconds(token.path("expires_in").asLong(3600));
        return accessToken;
    }

    private synchronized ServiceAccount account() throws Exception {
        if (account == null) {
            JsonNode json = JSON.readTree(Base64.getMimeDecoder().decode(properties.fcmServiceAccount().trim()));
            String pem = json.path("private_key").asText().replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
            String projectId = properties.fcmProjectId() != null && !properties.fcmProjectId().isBlank()
                    ? properties.fcmProjectId() : json.path("project_id").asText();
            account = new ServiceAccount(json.path("client_email").asText(), key,
                    json.path("token_uri").asText("https://oauth2.googleapis.com/token"), projectId);
        }
        return account;
    }

    private static String b64(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}
