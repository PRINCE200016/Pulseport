package com.pulseport.security;

import com.pulseport.auth.RefreshToken;
import com.pulseport.auth.RefreshTokenRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Unit tests for JwtService and RefreshTokenService.
 * No Spring context – pure unit tests using Mockito.
 */
@ExtendWith(MockitoExtension.class)
class JwtServiceTest {

    // 48-byte secret -> Base64 encodes to 64 chars (decodes back to 48 bytes > 32 minimum)
    private static final String VALID_SECRET =
            Base64.getEncoder().encodeToString(
                    "a-very-secret-key-that-is-exactly-48bytes!".getBytes());

    private JwtProperties properties;
    private Clock fixedClock;
    private JwtService jwtService;

    @Mock
    private RefreshTokenRepository refreshRepo;

    private RefreshTokenService refreshService;

    @BeforeEach
    void setUp() {
        properties  = new JwtProperties(VALID_SECRET, 10L, 30L);
        fixedClock  = Clock.fixed(Instant.parse("2026-10-10T00:00:00Z"), ZoneOffset.UTC);
        jwtService      = new JwtService(properties, fixedClock);
        jwtService.init();                          // simulate @PostConstruct

        refreshService  = new RefreshTokenService(properties, refreshRepo, fixedClock);
    }

    // =========================================================================
    // JwtService tests
    // =========================================================================

    @Nested
    @DisplayName("JwtService – access tokens")
    class AccessTokenTests {

        @Test
        @DisplayName("valid token round-trip preserves all claims")
        void roundTrip() {
            String token = jwtService.createAccessToken(1L, Role.PLATFORM_ADMIN, 100L, null);
            JwtService.AccessTokenClaims claims = jwtService.parseAccessToken(token);

            assertThat(claims.userId()).isEqualTo(1L);
            assertThat(claims.role()).isEqualTo(Role.PLATFORM_ADMIN);
            assertThat(claims.gymId()).isEqualTo(100L);
            assertThat(claims.branchId()).isNull();
        }

        @Test
        @DisplayName("expired token → TOKEN_EXPIRED")
        void expiredToken() {
            // Build a token whose exp is already 1 minute in the past.
            // JJWT's parser uses the real wall clock, so we set exp directly.
            var key  = Keys.hmacShaKeyFor(Base64.getDecoder().decode(properties.secret()));
            Date past = Date.from(Instant.now().minusSeconds(60));
            String token = Jwts.builder()
                    .subject("2")
                    .claim("role", Role.GYM_OWNER.name())
                    .issuer("pulseport")
                    .issuedAt(Date.from(Instant.now().minusSeconds(70)))
                    .expiration(past)
                    .signWith(key)
                    .compact();

            assertThatThrownBy(() -> jwtService.parseAccessToken(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.TOKEN_EXPIRED));
        }

        @Test
        @DisplayName("tampered signature → TOKEN_INVALID")
        void tamperedToken() {
            String token   = jwtService.createAccessToken(3L, Role.MEMBER, null, null);
            String tampered = token.substring(0, token.length() - 4) + "XXXX";

            assertThatThrownBy(() -> jwtService.parseAccessToken(tampered))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.TOKEN_INVALID));
        }

        @Test
        @DisplayName("wrong issuer → TOKEN_INVALID")
        void wrongIssuer() {
            var key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(properties.secret()));
            String token = Jwts.builder()
                    .subject("4")
                    .issuer("evil-issuer")
                    .signWith(key)
                    .compact();

            assertThatThrownBy(() -> jwtService.parseAccessToken(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.TOKEN_INVALID));
        }

        @Test
        @DisplayName("secret shorter than 32 bytes → fails at startup")
        void shortSecretFailsStartup() {
            String shortSecret = Base64.getEncoder().encodeToString("tooshort".getBytes());
            JwtProperties bad  = new JwtProperties(shortSecret, 10L, 30L);
            JwtService    svc  = new JwtService(bad, fixedClock);

            assertThatThrownBy(svc::init)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("at least 32 bytes");
        }
    }

    // =========================================================================
    // RefreshTokenService tests
    // =========================================================================

    @Nested
    @DisplayName("RefreshTokenService – rotation & revocation")
    class RefreshTokenTests {

        @Test
        @DisplayName("rotation: valid token → revoked + new token issued")
        void rotationHappyPath() {
            String rawToken = "dummy-raw-token-for-test";
            String hash     = RefreshTokenService.sha256Hex(rawToken);
            Instant now     = Instant.now(fixedClock);

            RefreshToken stored = RefreshToken.builder()
                    .id(1L)
                    .userId(42L)
                    .tokenHash(hash)
                    .expiresAt(now.plusSeconds(86400))
                    .createdAt(now)
                    .build();

            when(refreshRepo.findByTokenHash(hash)).thenReturn(Optional.of(stored));
            when(refreshRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            String newRaw = refreshService.rotate(rawToken);

            // Old token should have been marked revoked
            assertThat(stored.getRevokedAt()).isNotNull();
            // A new token (different string) is returned
            assertThat(newRaw).isNotEqualTo(rawToken);
            // save() called at least twice: once to revoke, once to persist new token
            verify(refreshRepo, atLeast(2)).save(any());
        }

        @Test
        @DisplayName("reuse of a revoked token → all user tokens deleted + TOKEN_INVALID")
        void revokedTokenReuseDeletesAll() {
            String rawToken  = "already-revoked-token";
            String hash      = RefreshTokenService.sha256Hex(rawToken);
            Instant now      = Instant.now(fixedClock);

            RefreshToken revoked = RefreshToken.builder()
                    .id(2L)
                    .userId(99L)
                    .tokenHash(hash)
                    .expiresAt(now.plusSeconds(86400))
                    .revokedAt(now.minusSeconds(60))   // already revoked
                    .createdAt(now.minusSeconds(120))
                    .build();

            when(refreshRepo.findByTokenHash(hash)).thenReturn(Optional.of(revoked));

            assertThatThrownBy(() -> refreshService.rotate(rawToken))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.TOKEN_INVALID));

            // All tokens for that user must have been deleted (theft detection)
            verify(refreshRepo).deleteByUserId(99L);
        }
    }
}
