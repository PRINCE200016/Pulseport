package com.pulseport.jobs;

import com.pulseport.audit.AuditService;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Step 3: ACTIVE subscriptions whose grace period ended before today become EXPIRED, in one
 * statement and one transaction, with a single SYSTEM audit row carrying the count.
 */
@Component
public class ExpireSubscriptionsStep implements DailyJobStep {

    public static final String NAME = "SUBSCRIPTIONS_EXPIRED";

    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final AuditService auditService;
    private final TransactionTemplate transaction;

    public ExpireSubscriptionsStep(GymSubscriptionRepository gymSubscriptionRepository, AuditService auditService,
                                   PlatformTransactionManager transactionManager) {
        this.gymSubscriptionRepository = gymSubscriptionRepository;
        this.auditService = auditService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return 300;
    }

    @Override
    public StepResult run(LocalDate today) {
        Integer expired = transaction.execute(tx -> {
            int count = gymSubscriptionRepository.expireLapsed(SubscriptionStatus.ACTIVE, SubscriptionStatus.EXPIRED, today);
            if (count > 0) {
                auditService.record("SUBSCRIPTIONS_EXPIRED", "GYM_SUBSCRIPTION", null, null,
                        Map.of("count", count, "runDate", today.toString()));
            }
            return count;
        });
        int count = expired == null ? 0 : expired;
        return new StepResult(NAME, count, count, 0, 0, List.of());
    }
}
