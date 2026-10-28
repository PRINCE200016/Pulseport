package com.pulseport.push;

import com.pulseport.common.BusinessException;
import com.pulseport.push.dto.PushDtos.SubscribeRequest;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** D85: Web Push encryption decrypts as a browser would (RFC 8291), the VAPID token verifies, endpoints must be public https. */
class WebPushCryptoTest {

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    /** The user agent's side of RFC 8291: decrypts an aes128gcm body with its private key and auth secret. */
    static byte[] decrypt(byte[] body, KeyPair ua, byte[] authSecret) throws Exception {
        ByteBuffer in = ByteBuffer.wrap(body);
        byte[] salt = new byte[16];
        in.get(salt);
        assertThat(in.getInt()).isEqualTo(WebPushCrypto.RECORD_SIZE);
        byte[] asPublic = new byte[in.get()];
        in.get(asPublic);
        byte[] record = new byte[in.remaining()];
        in.get(record);
        byte[] uaPublic = WebPushCrypto.encodePoint((ECPublicKey) ua.getPublic());
        byte[] ecdh = WebPushCrypto.ecdh((ECPrivateKey) ua.getPrivate(), WebPushCrypto.publicKey(asPublic));
        byte[] ikm = WebPushCrypto.hkdf(authSecret, ecdh,
                WebPushCrypto.concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublic, asPublic), 32);
        byte[] cek = WebPushCrypto.hkdf(salt, ikm, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
        byte[] nonce = WebPushCrypto.hkdf(salt, ikm, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] plain = cipher.doFinal(record);
        assertThat(plain[plain.length - 1]).isEqualTo((byte) 2);
        return Arrays.copyOf(plain, plain.length - 1);
    }

    @Test
    @DisplayName("the encrypted payload decrypts with the browser's keys")
    void roundTrip() throws Exception {
        KeyPair ua = WebPushCrypto.generate();
        byte[] auth = new byte[16];
        new SecureRandom().nextBytes(auth);
        byte[] payload = "{\"title\":\"नमस्ते\",\"link\":\"/app\"}".getBytes(StandardCharsets.UTF_8);

        byte[] body = WebPushCrypto.encrypt(payload, WebPushCrypto.b64(WebPushCrypto.encodePoint((ECPublicKey) ua.getPublic())),
                Base64.getUrlEncoder().encodeToString(auth));

        assertThat(decrypt(body, ua, auth)).isEqualTo(payload);
    }

    @Test
    @DisplayName("the VAPID token names the push service origin and verifies with the public key")
    void vapid() throws Exception {
        KeyPair server = WebPushCrypto.generate();
        String publicKey = WebPushCrypto.b64(WebPushCrypto.encodePoint((ECPublicKey) server.getPublic()));
        String privateKey = WebPushCrypto.b64(WebPushCrypto.encodePrivate((ECPrivateKey) server.getPrivate()));

        String header = WebPushCrypto.vapidAuthorization("https://fcm.googleapis.com/fcm/send/abc", "mailto:ops@example.com",
                publicKey, privateKey, Instant.parse("2026-10-28T00:00:00Z"));

        assertThat(header).startsWith("vapid t=").endsWith(", k=" + publicKey);
        String jwt = header.substring("vapid t=".length(), header.indexOf(", k="));
        String[] parts = jwt.split("\\.");
        String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        assertThat(claims).contains("\"aud\":\"https://fcm.googleapis.com\"", "\"sub\":\"mailto:ops@example.com\"");
        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(WebPushCrypto.publicKey(WebPushCrypto.decode(publicKey)));
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
    }

    @Test
    @DisplayName("a browser endpoint must be https to a public host name; config hides the key while Web Push is off")
    void endpointRules() {
        PushProperties off = new PushProperties(null, null, null, null, null, null, Duration.ofSeconds(1), false);
        PushService service = new PushService(off, mock(PushSubscriptionRepository.class), mock(WebPushSender.class),
                mock(FcmSender.class), Clock.systemUTC());
        TenantContext.set(1L, Role.MEMBER, 1L, 1L);
        for (String endpoint : new String[] {"http://push.example.com/x", "https://localhost/x", "https://127.0.0.1/x",
                "https://[::1]/x", "https://intranet/x", "not a url"}) {
            assertThatThrownBy(() -> service.subscribe(new SubscribeRequest(PushSubscription.Kind.WEB, endpoint, "k", "a")))
                    .as(endpoint).isInstanceOf(BusinessException.class);
        }
        assertThat(service.config().webEnabled()).isFalse();
        assertThat(service.config().vapidPublicKey()).isNull();
        assertThat(service.enabled()).isFalse();
        assertThat(off.toString()).doesNotContain("null,");
    }
}
