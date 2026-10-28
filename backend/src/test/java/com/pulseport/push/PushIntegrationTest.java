package com.pulseport.push;

import com.pulseport.auth.User;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * D85: devices register, a pushed notification reaches browsers (encrypted, VAPID) and the Android app
 * (FCM HTTP v1 with a service-account token) after commit, gone devices are removed, other types are not
 * pushed, and a user can only remove their own device. Push services and Google's token endpoint are stubbed.
 */
class PushIntegrationTest extends IntegrationTestSupport {

    private static final MockWebServer STUB = start();
    private static final KeyPair VAPID = keys();
    private static final String VAPID_PUBLIC = WebPushCrypto.b64(WebPushCrypto.encodePoint((ECPublicKey) VAPID.getPublic()));

    @Autowired private NotificationService notificationService;
    @Autowired private PushSubscriptionRepository repository;
    @Autowired private TransactionTemplate tx;

    private static MockWebServer start() {
        MockWebServer server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                String body = request.getBody().clone().readUtf8();
                if (path.equals("/token")) {
                    return new MockResponse().setHeader("Content-Type", "application/json")
                            .setBody("{\"access_token\":\"at-1\",\"expires_in\":3600,\"token_type\":\"Bearer\"}");
                }
                if (path.equals("/v1/projects/syno-test/messages:send")) {
                    return body.contains("fcm-gone")
                            ? new MockResponse().setResponseCode(404).setBody("{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}")
                            : new MockResponse().setBody("{\"name\":\"projects/syno-test/messages/1\"}");
                }
                return new MockResponse().setResponseCode(path.equals("/web/gone") ? 410 : 201);
            }
        });
        try {
            server.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return server;
    }

    private static KeyPair keys() {
        try {
            return WebPushCrypto.generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void push(DynamicPropertyRegistry registry) throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        String pem = "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        String account = "{\"type\":\"service_account\",\"project_id\":\"syno-test\",\"client_email\":\"push@syno-test.iam.gserviceaccount.com\","
                + "\"private_key\":\"" + pem.replace("\r", "").replace("\n", "\\n") + "\",\"token_uri\":\"" + STUB.url("/token") + "\"}";
        String base = STUB.url("/").toString().replaceAll("/$", "");
        registry.add("pulseport.push.vapid-public-key", () -> VAPID_PUBLIC);
        registry.add("pulseport.push.vapid-private-key", () -> WebPushCrypto.b64(WebPushCrypto.encodePrivate((ECPrivateKey) VAPID.getPrivate())));
        registry.add("pulseport.push.vapid-subject", () -> "mailto:ops@example.com");
        registry.add("pulseport.push.fcm-service-account", () -> Base64.getEncoder().encodeToString(account.getBytes(StandardCharsets.UTF_8)));
        registry.add("pulseport.push.fcm-base-url", () -> base);
        registry.add("pulseport.push.allow-insecure-endpoints", () -> "true");
    }

    @AfterAll
    static void stop() throws IOException {
        STUB.shutdown();
    }

    private void subscribe(String bearer, String json) throws Exception {
        mockMvc.perform(put("/api/v1/push/subscriptions").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("a renewal reminder is pushed to the member's browser and phone after commit; gone devices removed; others not pushed")
    void pushFlow() throws Exception {
        TenantFixture fx = createTenantFixture();
        User member = fx.gymA().branch1().members().get(0);
        String token = bearer(accessTokenFor(member));
        KeyPair ua = WebPushCrypto.generate();
        byte[] auth = new byte[16];
        new java.security.SecureRandom().nextBytes(auth);
        String uaPublic = WebPushCrypto.b64(WebPushCrypto.encodePoint((ECPublicKey) ua.getPublic()));

        mockMvc.perform(get("/api/v1/push/config").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.webEnabled").value(true))
                .andExpect(jsonPath("$.data.vapidPublicKey").value(VAPID_PUBLIC)).andExpect(jsonPath("$.data.fcmEnabled").value(true));
        mockMvc.perform(put("/api/v1/push/subscriptions").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"WEB\",\"token\":\"" + STUB.url("/web/ok") + "\"}")).andExpect(status().isBadRequest());
        subscribe(token, "{\"kind\":\"WEB\",\"token\":\"" + STUB.url("/web/ok") + "\",\"p256dh\":\"" + uaPublic + "\",\"auth\":\""
                + WebPushCrypto.b64(auth) + "\"}");
        subscribe(token, "{\"kind\":\"WEB\",\"token\":\"" + STUB.url("/web/gone") + "\",\"p256dh\":\"" + uaPublic + "\",\"auth\":\"" + WebPushCrypto.b64(auth) + "\"}");
        subscribe(token, "{\"kind\":\"FCM\",\"token\":\"fcm-ok-" + member.getId() + "\"}");
        subscribe(token, "{\"kind\":\"FCM\",\"token\":\"fcm-gone-" + member.getId() + "\"}");
        subscribe(token, "{\"kind\":\"FCM\",\"token\":\"fcm-ok-" + member.getId() + "\"}");
        assertThat(repository.findByUserIdOrderByLastSeenAtDesc(member.getId())).hasSize(4);

        tx.executeWithoutResult(s -> notificationService.notify(member, NotificationType.MEMBERSHIP_EXPIRY, "Renew soon",
                "Your membership ends in 7 days", "PUSH-TEST:" + member.getId(), false));

        Map<String, RecordedRequest> requests = new HashMap<>();
        for (int i = 0; i < 5; i++) {
            RecordedRequest r = STUB.takeRequest(10, TimeUnit.SECONDS);
            assertThat(r).as("request " + i).isNotNull();
            String body = r.getBody().clone().readUtf8();
            requests.put(r.getPath().equals("/v1/projects/syno-test/messages:send") ? (body.contains("fcm-gone") ? "fcm-gone" : "fcm-ok")
                    : r.getPath(), r);
        }
        RecordedRequest exchange = requests.get("/token");
        assertThat(exchange.getBody().readUtf8()).contains("grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer", "assertion=");

        RecordedRequest fcm = requests.get("fcm-ok");
        assertThat(fcm.getHeader("Authorization")).isEqualTo("Bearer at-1");
        assertThat(fcm.getBody().readUtf8()).contains("\"token\":\"fcm-ok-" + member.getId() + "\"", "\"link\":\"/app/me/membership\"",
                "\"type\":\"MEMBERSHIP_EXPIRY\"", "\"title\":\"Renew soon\"");

        RecordedRequest web = requests.get("/web/ok");
        assertThat(web.getHeader("Content-Encoding")).isEqualTo("aes128gcm");
        assertThat(web.getHeader("TTL")).isNotBlank();
        assertThat(web.getHeader("Authorization")).startsWith("vapid t=").endsWith(", k=" + VAPID_PUBLIC);
        String payload = new String(WebPushCryptoTest.decrypt(web.getBody().readByteArray(), ua, auth), StandardCharsets.UTF_8);
        assertThat(payload).contains("\"title\":\"Renew soon\"", "\"body\":\"Your membership ends in 7 days\"",
                "\"link\":\"/app/me/membership\"", "\"type\":\"MEMBERSHIP_EXPIRY\"");

        long deadline = System.currentTimeMillis() + 5000;
        while (repository.findByUserIdOrderByLastSeenAtDesc(member.getId()).size() > 2 && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertThat(repository.findByUserIdOrderByLastSeenAtDesc(member.getId())).extracting(PushSubscription::getToken)
                .containsExactlyInAnyOrder(STUB.url("/web/ok").toString(), "fcm-ok-" + member.getId());

        tx.executeWithoutResult(s -> notificationService.notify(member, NotificationType.BADGE_EARNED, "Badge", "Well done",
                "PUSH-TEST-BADGE:" + member.getId(), false));
        assertThat(STUB.takeRequest(1, TimeUnit.SECONDS)).isNull();

        String other = bearer(accessTokenFor(fx.gymA().branch1().members().get(1)));
        String fcmToken = "{\"kind\":\"FCM\",\"token\":\"fcm-ok-" + member.getId() + "\"}";
        mockMvc.perform(delete("/api/v1/push/subscriptions").header("Authorization", other).contentType(MediaType.APPLICATION_JSON)
                .content(fcmToken)).andExpect(status().isOk());
        assertThat(repository.findByKindAndToken(PushSubscription.Kind.FCM, "fcm-ok-" + member.getId())).isPresent();
        mockMvc.perform(delete("/api/v1/push/subscriptions").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(fcmToken)).andExpect(status().isOk());
        assertThat(repository.findByKindAndToken(PushSubscription.Kind.FCM, "fcm-ok-" + member.getId())).isEmpty();
    }
}
