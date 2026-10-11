package com.pulseport.jobs;

import com.pulseport.auth.PasswordResetOtp;
import com.pulseport.auth.PasswordResetOtpRepository;
import com.pulseport.auth.RefreshToken;
import com.pulseport.auth.RefreshTokenRepository;
import com.pulseport.auth.SetPasswordToken;
import com.pulseport.auth.SetPasswordTokenRepository;
import com.pulseport.auth.User;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DeleteExpiredTokensStepIntegrationTest extends IntegrationTestSupport {

    @Autowired private DeleteExpiredTokensStep step;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordResetOtpRepository passwordResetOtpRepository;
    @Autowired private SetPasswordTokenRepository setPasswordTokenRepository;

    @Test
    @DisplayName("deletes tokens, OTPs and set-password links expired over a week ago; keeps the rest")
    void deletesOnlyLongExpiredRows() {
        User user = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        Instant longExpired = Instant.now().minus(Duration.ofDays(8));
        Instant recentlyExpired = Instant.now().minus(Duration.ofDays(1));

        Long oldRefresh = refresh(user, longExpired);
        Long recentRefresh = refresh(user, recentlyExpired);
        Long oldOtp = otp(longExpired);
        Long recentOtp = otp(recentlyExpired);
        Long oldLink = link(user, longExpired);
        Long validLink = link(user, Instant.now().plus(Duration.ofDays(1)));

        StepResult result = step.run(LocalDate.now());

        assertThat(result.succeeded()).isTrue();
        assertThat(result.changed()).isGreaterThanOrEqualTo(3);
        assertThat(refreshTokenRepository.existsById(oldRefresh)).isFalse();
        assertThat(passwordResetOtpRepository.existsById(oldOtp)).isFalse();
        assertThat(setPasswordTokenRepository.existsById(oldLink)).isFalse();
        assertThat(refreshTokenRepository.existsById(recentRefresh)).isTrue();
        assertThat(passwordResetOtpRepository.existsById(recentOtp)).isTrue();
        assertThat(setPasswordTokenRepository.existsById(validLink)).isTrue();
    }

    private Long refresh(User user, Instant expiresAt) {
        return refreshTokenRepository.save(RefreshToken.builder().userId(user.getId())
                .tokenHash(unique("rt")).expiresAt(expiresAt).build()).getId();
    }

    private Long otp(Instant expiresAt) {
        return passwordResetOtpRepository.save(PasswordResetOtp.builder().email(unique("otp") + "@example.com")
                .otpHash(unique("h")).expiresAt(expiresAt).build()).getId();
    }

    private Long link(User user, Instant expiresAt) {
        return setPasswordTokenRepository.save(SetPasswordToken.builder().userId(user.getId())
                .tokenHash(unique("sp")).expiresAt(expiresAt).build()).getId();
    }
}
