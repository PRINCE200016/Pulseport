package com.pulseport.jobs;

import com.pulseport.auth.PasswordResetOtpRepository;
import com.pulseport.auth.RefreshTokenRepository;
import com.pulseport.auth.SetPasswordTokenRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Last step: deletes refresh tokens, password-reset OTPs and set-password links that expired more
 * than {@link #KEEP_AFTER_EXPIRY} ago, so these tables stay small on the free database. Uses the
 * real clock, not the run date: an expired row is useless whatever date the job runs for. The week
 * of margin keeps recently expired rows for support questions and refresh-token reuse detection.
 */
@Component
public class DeleteExpiredTokensStep implements DailyJobStep {

    public static final String NAME = "EXPIRED_TOKENS_DELETED";
    static final Duration KEEP_AFTER_EXPIRY = Duration.ofDays(7);

    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetOtpRepository passwordResetOtpRepository;
    private final SetPasswordTokenRepository setPasswordTokenRepository;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public DeleteExpiredTokensStep(RefreshTokenRepository refreshTokenRepository,
                                   PasswordResetOtpRepository passwordResetOtpRepository,
                                   SetPasswordTokenRepository setPasswordTokenRepository,
                                   Clock clock, PlatformTransactionManager transactionManager) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetOtpRepository = passwordResetOtpRepository;
        this.setPasswordTokenRepository = setPasswordTokenRepository;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return 900;
    }

    @Override
    public StepResult run(LocalDate today) {
        Instant cutoff = clock.instant().minus(KEEP_AFTER_EXPIRY);
        Integer deleted = transaction.execute(tx -> refreshTokenRepository.deleteExpiredBefore(cutoff)
                + passwordResetOtpRepository.deleteExpiredBefore(cutoff)
                + setPasswordTokenRepository.deleteExpiredBefore(cutoff));
        int count = deleted == null ? 0 : deleted;
        return new StepResult(NAME, count, count, 0, 0, List.of());
    }
}
