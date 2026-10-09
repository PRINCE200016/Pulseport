package com.pulseport.security;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * Service for creating and parsing <strong>access</strong> JWTs only.
 *
 * <p>Uses the JJWT 0.12.x non-deprecated API (Jwts.builder().subject()…,
 * Jwts.parser().verifyWith(key)…).  The secret is Base64-decoded at startup;
 * if it decodes to fewer than 32 bytes the application fails with a clear
 * message.</p>
 *
 * <p>Refresh tokens are <em>not</em> JWTs – see {@link RefreshTokenService}.</p>
 */
@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtProperties properties;
    private final Clock clock;

    private SecretKey signingKey;

    /** Validate and decode the Base64 secret; fail fast if too short. */
    @PostConstruct
    void init() {
        byte[] decoded = Base64.getDecoder().decode(properties.secret());
        if (decoded.length < 32) {
            throw new IllegalStateException(
                    "JWT secret must be at least 32 bytes after Base64 decoding (got %d bytes). "
                            .formatted(decoded.length)
                            + "Generate a strong secret with: openssl rand -base64 48");
        }
        this.signingKey = Keys.hmacShaKeyFor(decoded);
    }

    // ────────────────────────────────────────────────────────────────────────────
    // Typed record for parsed claims
    // ────────────────────────────────────────────────────────────────────────────

    /**
     * Strongly-typed result of {@link #parseAccessToken(String)}.
     */
    public record AccessTokenClaims(
            Long userId,
            Role role,
            Long gymId,
            Long branchId) {}

    // ────────────────────────────────────────────────────────────────────────────
    // Public API
    // ────────────────────────────────────────────────────────────────────────────

    /**
     * Creates a signed HS256 access token.
     *
     * @param userId   user primary key (JWT subject)
     * @param role     the user's role (stored as claim "role")
     * @param gymId    gym identifier, nullable
     * @param branchId branch identifier, nullable
     * @return compact JWS string
     */
    public String createAccessToken(Long userId, Role role, Long gymId, Long branchId) {
        Instant now = Instant.now(clock);
        Instant exp = now.plusSeconds(properties.accessTtlMin() * 60L);

        JwtBuilder builder = Jwts.builder()
                .subject(userId.toString())
                .claim("role", role.name())
                .issuer("pulseport")
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(signingKey);          // JJWT 0.12 picks HS256 from key size

        if (gymId != null)    builder.claim("gymId", gymId);
        if (branchId != null) builder.claim("branchId", branchId);

        return builder.compact();
    }

    /**
     * Parses and validates an access token.
     *
     * @param token compact JWS string from the Authorization header
     * @return typed {@link AccessTokenClaims}
     * @throws BusinessException(TOKEN_EXPIRED)  when the token is past its expiry
     * @throws BusinessException(TOKEN_INVALID)  for any other JWT problem
     */
    public AccessTokenClaims parseAccessToken(String token) {
        try {
            Jws<Claims> jws = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer("pulseport")
                    .clockSkewSeconds(30)
                    .build()
                    .parseSignedClaims(token);

            Claims c = jws.getPayload();

            Long userId   = Long.valueOf(c.getSubject());
            Role role     = Role.valueOf(c.get("role", String.class));
            Long gymId    = c.get("gymId", Long.class);
            Long branchId = c.get("branchId", Long.class);

            return new AccessTokenClaims(userId, role, gymId, branchId);

        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.TOKEN_EXPIRED, "Access token expired");
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Invalid access token");
        }
    }
}
