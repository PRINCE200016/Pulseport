package com.pulseport.security;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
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
public class JwtService {

    public static final String DEV_DEFAULT_SECRET = "bG9jYWwtZGV2LW9ubHktcHVsc2Vwb3J0LWp3dC1zZWNyZXQta2V5LTQ4Ynl0ZXM=";

    private final JwtProperties properties;
    private final Clock clock;
    private final Environment environment;

    private SecretKey signingKey;

    @Autowired
    public JwtService(JwtProperties properties, Clock clock, Environment environment) {
        this.properties = properties;
        this.clock = clock;
        this.environment = environment;
    }

    public JwtService(JwtProperties properties, Clock clock) {
        this(properties, clock, null);
    }

    /** Validate and decode the Base64 secret; fail fast if prod has dev default or secret is too short. */
    @PostConstruct
    void init() {
        if (environment != null && Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
            if (properties.secret() == null || properties.secret().isBlank() || DEV_DEFAULT_SECRET.equals(properties.secret().trim())) {
                throw new IllegalStateException(
                        "Startup failed: Active profile is 'prod' but pulseport.jwt.secret is missing, blank, or equals the insecure dev default secret. "
                                + "A secure JWT_SECRET environment variable must be provided in production.");
            }
        }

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
            Long branchId,
            boolean mustChangePassword) {}

    // ────────────────────────────────────────────────────────────────────────────
    // Public API
    // ────────────────────────────────────────────────────────────────────────────

    /**
     * Creates a signed HS256 access token with mustChangePassword flag.
     *
     * @param userId             user primary key (JWT subject)
     * @param role               the user's role (stored as claim "role")
     * @param gymId              gym identifier, nullable
     * @param branchId           branch identifier, nullable
     * @param mustChangePassword whether the user must change password before full access
     * @return compact JWS string
     */
    public String createAccessToken(Long userId, Role role, Long gymId, Long branchId, boolean mustChangePassword) {
        Instant now = Instant.now(clock);
        Instant exp = now.plusSeconds(properties.accessTtlMin() * 60L);

        JwtBuilder builder = Jwts.builder()
                .subject(userId.toString())
                .claim("role", role.name())
                .claim("mcp", mustChangePassword)
                .issuer("pulseport")
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(signingKey);          // JJWT 0.12 picks HS256 from key size

        if (gymId != null)    builder.claim("gymId", gymId);
        if (branchId != null) builder.claim("branchId", branchId);

        return builder.compact();
    }

    /**
     * Creates a signed HS256 access token without mustChangePassword flag (defaults to false).
     */
    public String createAccessToken(Long userId, Role role, Long gymId, Long branchId) {
        return createAccessToken(userId, role, gymId, branchId, false);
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
                    .clock(() -> Date.from(clock.instant()))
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
            Boolean mcp   = c.get("mcp", Boolean.class);
            boolean mustChangePassword = Boolean.TRUE.equals(mcp);

            return new AccessTokenClaims(userId, role, gymId, branchId, mustChangePassword);

        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.TOKEN_EXPIRED, "Access token expired");
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Invalid access token");
        }
    }
}
