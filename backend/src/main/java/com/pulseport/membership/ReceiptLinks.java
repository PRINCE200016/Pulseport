package com.pulseport.membership;

import com.pulseport.security.JwtProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Short-lived links to one receipt PDF that work without a bearer token (D70), for opening in a
 * browser, the Android app's viewer or a WhatsApp share. The token names the membership, its gym, the
 * language and the expiry, and is signed with HMAC-SHA256. The key is derived from JWT_SECRET for
 * this purpose alone (HMAC of a fixed label), so no new secret has to be configured and a receipt
 * token can never pass as a JWT or the other way round. Tokens are never logged.
 */
@Component
public class ReceiptLinks {

    public static final Duration LIFETIME = Duration.ofMinutes(5);
    private static final String LABEL = "syno-receipt-link-v1";
    private static final String RECEIPT = "receipt";
    /** The purpose of member report links (D97). */
    public static final String REPORT = "report";
    private static final Pattern TOKEN = Pattern.compile("^(\\d{1,18})\\.(\\d{1,12})\\.(en|hi)\\.([A-Za-z0-9_-]{43})$");

    private final byte[] key;
    private final Clock clock;

    public ReceiptLinks(JwtProperties jwtProperties, Clock clock) {
        this.key = hmac(jwtProperties.secret().getBytes(StandardCharsets.UTF_8), LABEL);
        this.clock = clock;
    }

    /** A token for this receipt, valid for {@link #LIFETIME}. */
    public Issued issue(Long membershipId, Long gymId, String lang) {
        return issue(RECEIPT, membershipId, gymId, lang);
    }

    /**
     * A token for another document of the same kind of link (D97: "report" for a member report). The purpose
     * is signed, so a token of one purpose never opens another.
     */
    public Issued issue(String purpose, Long id, Long gymId, String lang) {
        Instant expiresAt = Instant.now(clock).plus(LIFETIME);
        long exp = expiresAt.getEpochSecond();
        return new Issued(id + "." + exp + "." + lang + "." + signature(purpose, id, gymId, exp, lang), expiresAt);
    }

    public record Issued(String token, Instant expiresAt) {}

    /** The membership and language a token was issued for, if it is well-formed and not expired; the signature is checked by {@link #verify}. */
    public Optional<Claim> parse(String token) {
        Matcher m = token == null ? null : TOKEN.matcher(token);
        if (m == null || !m.matches()) return Optional.empty();
        long exp = Long.parseLong(m.group(2));
        if (Instant.now(clock).getEpochSecond() > exp) return Optional.empty();
        return Optional.of(new Claim(Long.parseLong(m.group(1)), exp, m.group(3), m.group(4)));
    }

    public record Claim(Long membershipId, long exp, String lang, String signature) {}

    /** True when the claim was signed for this membership of this gym (constant-time comparison). */
    public boolean verify(Claim claim, Long gymId) {
        return verify(RECEIPT, claim, gymId);
    }

    /** True when the claim was signed for this purpose and this id of this gym (constant-time comparison). */
    public boolean verify(String purpose, Claim claim, Long gymId) {
        byte[] expected = signature(purpose, claim.membershipId(), gymId, claim.exp(), claim.lang()).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, claim.signature().getBytes(StandardCharsets.US_ASCII));
    }

    private String signature(String purpose, Long id, Long gymId, long exp, String lang) {
        byte[] mac = hmac(key, purpose + "|" + id + "|" + gymId + "|" + exp + "|" + lang);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac);
    }

    private static byte[] hmac(byte[] key, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
