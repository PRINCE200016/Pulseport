package com.pulseport.security;

import com.pulseport.auth.RefreshToken;
import com.pulseport.auth.RefreshTokenRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Service that creates, validates, rotates and revokes <strong>non-JWT</strong> refresh tokens.
 *
 * <p>Tokens are 32 random bytes, Base64-URL-encoded for transport.
 * The raw token is never persisted – only a SHA-256 hex hash is stored
 * in {@code refresh_tokens.token_hash}.</p>
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final JwtProperties properties;
    private final RefreshTokenRepository repo;
    private final Clock clock;

    // ────────────────────────────────────────────────────────────────────────────
    // Public API
    // ────────────────────────────────────────────────────────────────────────────

    /**
     * Creates and persists a new refresh token for the given user.
     *
     * @return the raw (unhashed) token to be sent to the client
     */
    @Transactional
    public String create(Long userId) {
        String raw = generateRawToken();
        String hash = sha256Hex(raw);
        Instant now = Instant.now(clock);
        Instant expires = now.plusSeconds(properties.refreshTtlDays() * 24L * 3600L);

        RefreshToken entity = RefreshToken.builder()
                .userId(userId)
                .tokenHash(hash)
                .expiresAt(expires)
                .createdAt(now)
                .build();

        repo.save(entity);
        return raw;
    }

    public record RotationResult(String rawToken, Long userId) {}

    /**
     * Rotates an existing valid refresh token.
     *
     * <p>If the supplied token has already been revoked, <strong>all</strong> active tokens
     * for that user are revoked (theft detection) and {@code TOKEN_INVALID} is thrown.</p>
     *
     * @param rawToken the raw token from the HttpOnly cookie
     * @return a fresh raw token
     */
    @Transactional
    public String rotate(String rawToken) {
        return rotateWithUser(rawToken).rawToken();
    }

    /**
     * Rotates an existing valid refresh token and returns both the new token and associated user ID.
     */
    @Transactional
    public RotationResult rotateWithUser(String rawToken) {
        RefreshToken token = findValidTokenOrThrow(rawToken);
        token.setRevokedAt(Instant.now(clock));
        repo.save(token);
        String freshRaw = create(token.getUserId());
        return new RotationResult(freshRaw, token.getUserId());
    }

    /**
     * Revokes all active refresh tokens for the given user.
     */
    @Transactional
    public void revokeAllForUser(Long userId) {
        repo.revokeAllActiveByUserId(userId, Instant.now(clock));
    }

    /**
     * Revokes the supplied token (used on logout).
     * Silently succeeds if the token is already revoked or not found.
     */
    @Transactional
    public void revoke(String rawToken) {
        repo.findByTokenHash(sha256Hex(rawToken)).ifPresent(token -> {
            token.setRevokedAt(Instant.now(clock));
            repo.save(token);
        });
    }

    // ────────────────────────────────────────────────────────────────────────────
    // Internal helpers
    // ────────────────────────────────────────────────────────────────────────────

    /** Generate a URL-safe Base64 string from 32 random bytes. */
    String generateRawToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private RefreshToken findValidTokenOrThrow(String rawToken) {
        RefreshToken token = repo.findByTokenHash(sha256Hex(rawToken))
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.TOKEN_INVALID, "Refresh token not found"));

        Instant now = Instant.now(clock);

        if (token.isRevoked()) {
            // Reuse of a revoked token → theft detection: revoke all active tokens (keep for audit)
            repo.revokeAllActiveByUserId(token.getUserId(), now);
            throw new BusinessException(ErrorCode.TOKEN_INVALID,
                    "Refresh token was already revoked – all sessions terminated");
        }

        if (token.getExpiresAt().isBefore(now)) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Refresh token expired");
        }

        return token;
    }

    public static String sha256Hex(String data) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(data.getBytes(UTF_8));
            var sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to compute SHA-256", e);
        }
    }
}
