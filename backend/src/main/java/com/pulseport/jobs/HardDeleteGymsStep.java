package com.pulseport.jobs;

import com.pulseport.datarights.GymPurgeService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymAction;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymStatusService;
import com.pulseport.platform.PlatformSettingsRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Step 7 (spec 4.10, 4.9): hard-deletes gyms whose retention period is over. A DELETION_SCHEDULED gym
 * scheduled at least deletion_retention_days ago becomes DELETED (through {@link GymStatusService},
 * audited as SYSTEM) and its data is purged; a DELETED gym whose earlier purge was interrupted is
 * finished. Each gym is handled on its own; a failure is counted and retried by the next run.
 */
@Component
@Slf4j
public class HardDeleteGymsStep implements DailyJobStep {

    public static final String NAME = "GYMS_HARD_DELETED";

    private final GymRepository gymRepository;
    private final GymStatusService gymStatusService;
    private final GymPurgeService gymPurgeService;
    private final PlatformSettingsRepository platformSettingsRepository;
    private final Clock clock;
    private final TransactionTemplate perGym;

    public HardDeleteGymsStep(GymRepository gymRepository, GymStatusService gymStatusService, GymPurgeService gymPurgeService,
                              PlatformSettingsRepository platformSettingsRepository, Clock clock,
                              PlatformTransactionManager transactionManager) {
        this.gymRepository = gymRepository;
        this.gymStatusService = gymStatusService;
        this.gymPurgeService = gymPurgeService;
        this.platformSettingsRepository = platformSettingsRepository;
        this.clock = clock;
        this.perGym = new TransactionTemplate(transactionManager);
        this.perGym.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return 890;
    }

    @Override
    public StepResult run(LocalDate today) {
        // Settings are read only when some gym is scheduled; on most days there is nothing to do
        boolean anyScheduled = gymRepository.existsByStatus(GymStatus.DELETION_SCHEDULED);
        Instant cutoff = anyScheduled ? clock.instant().minus(Duration.ofDays(retentionDays())) : Instant.MIN;
        Set<Long> ids = new LinkedHashSet<>(anyScheduled ? gymRepository.findIdsDueForDeletion(cutoff) : List.of());
        ids.addAll(gymRepository.findIdsAwaitingPurge());
        int changed = 0;
        int skipped = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        for (Long gymId : ids) {
            try {
                Boolean due = perGym.execute(tx -> {
                    Gym gym = gymRepository.findByIdForUpdate(gymId).orElse(null);
                    if (gym == null) {
                        return false;
                    }
                    if (gym.getStatus() == GymStatus.DELETION_SCHEDULED && !gym.getDeletionScheduledAt().isAfter(cutoff)) {
                        gymStatusService.transition(gymId, GymAction.DELETE, "Retention period ended on " + today);
                        return true;
                    }
                    return gym.getStatus() == GymStatus.DELETED && gym.getPurgedAt() == null;
                });
                if (Boolean.TRUE.equals(due)) {
                    gymPurgeService.purge(gymId);
                    changed++;
                } else {
                    skipped++; // cancelled or already purged meanwhile
                }
            } catch (RuntimeException e) {
                log.error("Hard delete failed for gym {}", gymId, e);
                failed++;
                if (errors.size() < StepResult.MAX_ERRORS) {
                    errors.add("gym " + gymId + ": " + e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            }
        }
        return new StepResult(name(), ids.size(), changed, skipped, failed, List.copyOf(errors));
    }

    private int retentionDays() {
        return platformSettingsRepository.current().getDeletionRetentionDays();
    }
}
