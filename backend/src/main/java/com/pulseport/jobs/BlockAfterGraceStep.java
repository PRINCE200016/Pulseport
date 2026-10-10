package com.pulseport.jobs;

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

/**
 * Step 2 (spec 4.10, D15 auto-block = yes): a GRACE gym whose grace period ended before today
 * becomes BLOCKED. A renewal recorded on the last grace day returns the gym to ACTIVE, so it is no
 * longer a candidate.
 */
@Component
public class BlockAfterGraceStep extends GymTransitionStep {

    public static final String NAME = "GYMS_TO_BLOCKED";

    private final GymSubscriptionRepository gymSubscriptionRepository;

    public BlockAfterGraceStep(GymRepository gymRepository, GymStatusService gymStatusService,
                               PlatformTransactionManager transactionManager,
                               GymSubscriptionRepository gymSubscriptionRepository) {
        super(gymRepository, gymStatusService, transactionManager);
        this.gymSubscriptionRepository = gymSubscriptionRepository;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return 200;
    }

    @Override
    protected GymStatus from() {
        return GymStatus.GRACE;
    }

    @Override
    protected GymAction action() {
        return GymAction.END_GRACE;
    }

    @Override
    protected List<Long> candidates(LocalDate today) {
        return gymRepository.findIdsWithGraceEnded(GymStatus.GRACE, SubscriptionStatus.CANCELLED, today);
    }

    @Override
    protected boolean stillDue(Long gymId, LocalDate today) {
        return !gymSubscriptionRepository.existsByGymIdAndStatusNotAndGraceEndDateGreaterThanEqual(
                gymId, SubscriptionStatus.CANCELLED, today);
    }

    @Override
    protected String reason(LocalDate today) {
        return "Grace period ended without renewal; blocked on " + today;
    }
}
