package com.pulseport.jobs;

import com.pulseport.buddy.AiMessageRepository;
import com.pulseport.buddy.AiProperties;
import com.pulseport.staffbuddy.StaffAiMessageRepository;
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
 * Deletes Pulse Buddy chat messages, member and staff (D38), older than the retention period (BR: 30 days,
 * pulseport.ai.retention-days). Idempotent: a second run on the same day finds nothing more to delete. Uses
 * the real clock, like {@link PurgeExpiredAnnouncementsStep}.
 */
@Component
public class DeleteOldBuddyMessagesStep implements DailyJobStep {

    public static final String NAME = "OLD_BUDDY_MESSAGES_DELETED";

    private final AiMessageRepository messageRepository;
    private final StaffAiMessageRepository staffMessageRepository;
    private final AiProperties properties;
    private final Clock clock;
    private final TransactionTemplate transaction;

    DeleteOldBuddyMessagesStep(AiMessageRepository messageRepository, StaffAiMessageRepository staffMessageRepository,
                               AiProperties properties, Clock clock, PlatformTransactionManager transactionManager) {
        this.messageRepository = messageRepository;
        this.staffMessageRepository = staffMessageRepository;
        this.properties = properties;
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
        return 870;
    }

    @Override
    public StepResult run(LocalDate today) {
        Integer deleted = transaction.execute(tx -> {
            Instant cutoff = clock.instant().minus(Duration.ofDays(properties.retentionDays()));
            return messageRepository.deleteOlderThan(cutoff) + staffMessageRepository.deleteOlderThan(cutoff);
        });
        int count = deleted == null ? 0 : deleted;
        return new StepResult(name(), count, count, 0, 0, List.of());
    }
}
