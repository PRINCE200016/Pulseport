package com.pulseport.jobs;

import com.pulseport.notification.AnnouncementRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/**
 * Deletes announcements that expired more than {@link #KEEP_AFTER_EXPIRY} ago, so the table stays small on
 * the free database while staff still see recently expired ones. Uses the real clock, like
 * {@link DeleteExpiredTokensStep}.
 */
@Component
class PurgeExpiredAnnouncementsStep implements DailyJobStep {

    static final Duration KEEP_AFTER_EXPIRY = Duration.ofDays(30);

    private final AnnouncementRepository announcementRepository;
    private final Clock clock;
    private final TransactionTemplate transaction;

    PurgeExpiredAnnouncementsStep(AnnouncementRepository announcementRepository, Clock clock,
                                  PlatformTransactionManager transactionManager) {
        this.announcementRepository = announcementRepository;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public String name() {
        return "EXPIRED_ANNOUNCEMENTS_DELETED";
    }

    @Override
    public int order() {
        return 880;
    }

    @Override
    public StepResult run(LocalDate today) {
        Integer deleted = transaction.execute(tx -> announcementRepository.deleteExpiredBefore(clock.instant().minus(KEEP_AFTER_EXPIRY)));
        int count = deleted == null ? 0 : deleted;
        return new StepResult(name(), count, count, 0, 0, List.of());
    }
}
