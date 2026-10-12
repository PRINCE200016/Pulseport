package com.pulseport.jobs;

import com.pulseport.buddy.AiMessageRepository;
import com.pulseport.platform.PlatformSettingsRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/**
 * Deletes Pulse Buddy chat messages older than the platform's chat retention (BR-18, default 30
 * days). Idempotent: a second run on the same day finds nothing older. Uses the real clock, like
 * {@link DeleteExpiredTokensStep}.
 */
@Component
class DeleteOldBuddyChatsStep implements DailyJobStep {

    static final String NAME = "BUDDY_CHATS_DELETED";

    private final AiMessageRepository messageRepository;
    private final PlatformSettingsRepository settingsRepository;
    private final Clock clock;
    private final TransactionTemplate transaction;

    DeleteOldBuddyChatsStep(AiMessageRepository messageRepository, PlatformSettingsRepository settingsRepository, Clock clock,
                            PlatformTransactionManager transactionManager) {
        this.messageRepository = messageRepository;
        this.settingsRepository = settingsRepository;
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
        return 950;
    }

    @Override
    public StepResult run(LocalDate today) {
        Integer deleted = transaction.execute(tx -> messageRepository.deleteOlderThan(
                clock.instant().minus(Duration.ofDays(settingsRepository.current().getChatRetentionDays()))));
        int count = deleted == null ? 0 : deleted;
        return new StepResult(name(), count, count, 0, 0, List.of());
    }
}
