package com.pulseport.jobs;

import com.pulseport.audit.AuditService;
import com.pulseport.gym.GymAction;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymStatusService;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Step 1 (spec 4.10): an ACTIVE gym with no ACTIVE subscription covering today or later moves to
 * GRACE. ACTIVE gyms without any subscription are left alone (approval always creates one) but are
 * reported as warnings with their ids, and recorded in one SYSTEM audit row per run.
 */
@Component
public class StartGracePeriodStep extends GymTransitionStep {

    public static final String NAME = "GYMS_TO_GRACE";

    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final AuditService auditService;

    public StartGracePeriodStep(GymRepository gymRepository, GymStatusService gymStatusService,
                                PlatformTransactionManager transactionManager,
                                GymSubscriptionRepository gymSubscriptionRepository,
                                AuditService auditService) {
        super(gymRepository, gymStatusService, transactionManager);
        this.gymSubscriptionRepository = gymSubscriptionRepository;
        this.auditService = auditService;
    }

    @Override
    public StepResult run(LocalDate today) {
        StepResult result = super.run(today);
        List<Long> withoutSubscription = gymRepository.findIdsWithoutSubscription(
                GymStatus.ACTIVE, SubscriptionStatus.CANCELLED);
        if (withoutSubscription.isEmpty()) {
            return result;
        }
        StepResult withWarnings = result.withWarnings(withoutSubscription.size(), withoutSubscription);
        auditService.record("GYMS_WITHOUT_SUBSCRIPTION", "GYM", null, null, Map.of(
                "count", withoutSubscription.size(),
                "gymIds", withWarnings.warningGymIds(),
                "runDate", today.toString()));
        return withWarnings;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return 100;
    }

    @Override
    protected GymStatus from() {
        return GymStatus.ACTIVE;
    }

    @Override
    protected GymAction action() {
        return GymAction.START_GRACE;
    }

    @Override
    protected List<Long> candidates(LocalDate today) {
        return gymRepository.findIdsWithCoverageEnded(GymStatus.ACTIVE, SubscriptionStatus.ACTIVE,
                SubscriptionStatus.CANCELLED, today);
    }

    @Override
    protected boolean stillDue(Long gymId, LocalDate today) {
        return !gymSubscriptionRepository.existsByGymIdAndStatusAndEndDateGreaterThanEqual(
                gymId, SubscriptionStatus.ACTIVE, today);
    }

    @Override
    protected String reason(LocalDate today) {
        return "Subscription ended; grace period started on " + today;
    }
}
