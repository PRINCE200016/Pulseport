package com.pulseport.auth;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/**
 * Single-use set-password links for accounts created without a password (bulk-imported members,
 * staff). A link is valid for 72 hours; issuing a new link retires the older ones; using a link
 * sets the password, clears must_change_password and signs the user out everywhere.
 *
 * <p>An unknown, used or expired link is VALIDATION_ERROR on the token field (not TOKEN_INVALID,
 * which the frontend treats as an expired session).</p>
 */
@Service
@RequiredArgsConstructor
public class SetPasswordService {

    static final Duration VALIDITY = Duration.ofHours(72);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SetPasswordTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final AccountStateCache accountStateCache;
    private final Clock clock;

    /**
     * Creates a link token for the user and returns the raw value, which goes only into the email.
     * Joins the caller's transaction, so a rolled-back account creation leaves no token.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public String issue(Long userId) {
        Instant now = Instant.now(clock);
        tokenRepository.retireUnused(userId, now);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = HexFormat.of().formatHex(bytes);
        tokenRepository.save(SetPasswordToken.builder()
                .userId(userId)
                .tokenHash(RefreshTokenService.sha256Hex(raw))
                .expiresAt(now.plus(VALIDITY))
                .createdAt(now)
                .build());
        return raw;
    }

    @Transactional
    public void setPassword(String rawToken, String password) {
        Instant now = Instant.now(clock);
        SetPasswordToken token = tokenRepository.findByTokenHashForUpdate(RefreshTokenService.sha256Hex(rawToken.trim()))
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(now))
                .orElseThrow(SetPasswordService::invalidLink);
        User user = userRepository.findById(token.getUserId()).orElseThrow(SetPasswordService::invalidLink);

        user.setPasswordHash(passwordEncoder.encode(password));
        user.setMustChangePassword(false);
        userRepository.save(user);
        token.setUsedAt(now);
        tokenRepository.save(token);

        refreshTokenService.revokeAllForUser(user.getId());
        accountStateCache.evictUser(user.getId());
    }

    private static BusinessException invalidLink() {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, "This link is invalid or has expired. Ask for a new one.",
                List.of(new ApiResponse.FieldErrorItem("token", "Invalid or expired link")));
    }
}
