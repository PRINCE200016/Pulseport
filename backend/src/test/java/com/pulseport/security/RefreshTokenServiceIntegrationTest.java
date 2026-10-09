package com.pulseport.security;

import com.pulseport.auth.RefreshToken;
import com.pulseport.auth.RefreshTokenRepository;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers
class RefreshTokenServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("pulseport_test")
            .withUsername("postgres")
            .withPassword("postgres");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("pulseport.jwt.secret", () -> "dGVzdC1qd3Qtc2VjcmV0LXZlcnktbG9uZy1zdHJpbmctZm9yLXRlc3Rpbmctb25seS0zMmNoYXJz");
        registry.add("pulseport.jwt.access-ttl-min", () -> "15");
        registry.add("pulseport.jwt.refresh-ttl-days", () -> "30");
    }

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UserRepository userRepository;

    private Long testUserId;

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();

        User testUser = userRepository.findByEmailIgnoreCase("test-refresh-user@pulseport.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .role(Role.PLATFORM_ADMIN)
                        .email("test-refresh-user@pulseport.com")
                        .fullName("Test Refresh User")
                        .userCode("TESTREF01")
                        .passwordHash("$2a$10$abcdefghijklmnopqrstuvwxyz1234567890abcdefghijklmnopqr")
                        .status("ACTIVE")
                        .mustChangePassword(false)
                        .uiLanguage("en")
                        .build()));

        testUserId = testUser.getId();
    }

    @Test
    @DisplayName("issue: creates a valid raw token and persists SHA-256 hash in database")
    void issueRefreshToken() {
        String rawToken = refreshTokenService.create(testUserId);
        assertThat(rawToken).isNotBlank();

        String hash = RefreshTokenService.sha256Hex(rawToken);
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash(hash);

        assertThat(found).isPresent();
        RefreshToken token = found.get();
        assertThat(token.getUserId()).isEqualTo(testUserId);
        assertThat(token.getRevokedAt()).isNull();
        assertThat(token.getExpiresAt()).isAfter(Instant.now());
    }

    @Test
    @DisplayName("rotate: revokes the old token and issues a fresh one")
    void rotateRefreshToken() {
        String rawToken1 = refreshTokenService.create(testUserId);
        String rawToken2 = refreshTokenService.rotate(rawToken1);

        assertThat(rawToken2).isNotBlank().isNotEqualTo(rawToken1);

        String hash1 = RefreshTokenService.sha256Hex(rawToken1);
        String hash2 = RefreshTokenService.sha256Hex(rawToken2);

        RefreshToken oldToken = refreshTokenRepository.findByTokenHash(hash1).orElseThrow();
        RefreshToken newToken = refreshTokenRepository.findByTokenHash(hash2).orElseThrow();

        assertThat(oldToken.getRevokedAt()).isNotNull();
        assertThat(newToken.getRevokedAt()).isNull();
        assertThat(newToken.getUserId()).isEqualTo(testUserId);
    }

    @Test
    @DisplayName("expired -> TOKEN_INVALID on rotate")
    void expiredTokenThrowsTokenInvalid() {
        String rawToken = "expired-token-raw-testing-value-99";
        String hash = RefreshTokenService.sha256Hex(rawToken);

        refreshTokenRepository.save(RefreshToken.builder()
                .userId(testUserId)
                .tokenHash(hash)
                .expiresAt(Instant.now().minus(Duration.ofDays(2)))
                .createdAt(Instant.now().minus(Duration.ofDays(30)))
                .build());

        assertThatThrownBy(() -> refreshTokenService.rotate(rawToken))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.TOKEN_INVALID));
    }

    @Test
    @DisplayName("revoked reuse -> all user active tokens revoked for auditing and throws TOKEN_INVALID")
    void revokedReuseRevokesAllUserTokens() {
        // Step 1: Create token 1 and rotate it to token 2 (token 1 is now revoked)
        String rawToken1 = refreshTokenService.create(testUserId);
        String rawToken2 = refreshTokenService.rotate(rawToken1);

        // Step 2: Create a second active token (e.g. from another active device)
        String rawToken3 = refreshTokenService.create(testUserId);

        String hash1 = RefreshTokenService.sha256Hex(rawToken1);
        String hash2 = RefreshTokenService.sha256Hex(rawToken2);
        String hash3 = RefreshTokenService.sha256Hex(rawToken3);

        assertThat(refreshTokenRepository.findByTokenHash(hash1).orElseThrow().getRevokedAt()).isNotNull();
        assertThat(refreshTokenRepository.findByTokenHash(hash2).orElseThrow().getRevokedAt()).isNull();
        assertThat(refreshTokenRepository.findByTokenHash(hash3).orElseThrow().getRevokedAt()).isNull();

        // Step 3: Malicious reuse of rawToken1 (already revoked)
        assertThatThrownBy(() -> refreshTokenService.rotate(rawToken1))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.TOKEN_INVALID));

        // Step 4: Verify ALL tokens for this user are now revoked in DB (theft detection / audit retention)
        RefreshToken token2AfterTheft = refreshTokenRepository.findByTokenHash(hash2).orElseThrow();
        RefreshToken token3AfterTheft = refreshTokenRepository.findByTokenHash(hash3).orElseThrow();

        assertThat(token2AfterTheft.getRevokedAt()).isNotNull();
        assertThat(token3AfterTheft.getRevokedAt()).isNotNull();
    }

    @Test
    @DisplayName("logout revokes the token")
    void logoutRevokesToken() {
        String rawToken = refreshTokenService.create(testUserId);
        String hash = RefreshTokenService.sha256Hex(rawToken);

        RefreshToken tokenBefore = refreshTokenRepository.findByTokenHash(hash).orElseThrow();
        assertThat(tokenBefore.getRevokedAt()).isNull();

        refreshTokenService.revoke(rawToken);

        RefreshToken tokenAfter = refreshTokenRepository.findByTokenHash(hash).orElseThrow();
        assertThat(tokenAfter.getRevokedAt()).isNotNull();
    }
}
