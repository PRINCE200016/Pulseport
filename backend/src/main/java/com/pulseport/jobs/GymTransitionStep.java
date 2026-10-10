package com.pulseport.jobs;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymAction;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymStatusService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Base for daily job steps that move gyms from one status to another.
 *
 * <p>Each gym is handled in its own transaction: the gym row is locked, the condition is
 * re-checked (a renewal recorded a moment earlier locks the same row and wins), and the change goes
 * through {@link GymStatusService}, which audits it as SYSTEM and evicts the status cache. A failure
 * for one gym is counted and does not affect the others.</p>
 */
@Slf4j
abstract class GymTransitionStep implements DailyJobStep {

    private enum Outcome { CHANGED, SKIPPED }

    protected final GymRepository gymRepository;
    private final GymStatusService gymStatusService;
    private final TransactionTemplate perGymTransaction;

    protected GymTransitionStep(GymRepository gymRepository, GymStatusService gymStatusService,
                                PlatformTransactionManager transactionManager) {
        this.gymRepository = gymRepository;
        this.gymStatusService = gymStatusService;
        this.perGymTransaction = new TransactionTemplate(transactionManager);
        this.perGymTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Status the gym must have now. */
    protected abstract GymStatus from();

    protected abstract GymAction action();

    protected abstract List<Long> candidates(LocalDate today);

    /** Re-checked inside the gym's transaction, after the row lock is taken. */
    protected abstract boolean stillDue(Long gymId, LocalDate today);

    protected abstract String reason(LocalDate today);

    @Override
    public StepResult run(LocalDate today) {
        List<Long> ids = candidates(today);
        int changed = 0;
        int skipped = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();

        for (Long gymId : ids) {
            try {
                Outcome outcome = perGymTransaction.execute(tx -> {
                    Gym gym = gymRepository.findByIdForUpdate(gymId).orElse(null);
                    if (gym == null || gym.getStatus() != from() || !stillDue(gymId, today)) {
                        return Outcome.SKIPPED;
                    }
                    gymStatusService.transition(gymId, action(), reason(today));
                    return Outcome.CHANGED;
                });
                if (outcome == Outcome.CHANGED) {
                    changed++;
                } else {
                    skipped++;
                }
            } catch (BusinessException e) {
                if (e.getErrorCode() == ErrorCode.INVALID_STATUS_TRANSITION) {
                    skipped++;
                } else {
                    failed++;
                    addError(errors, gymId, e);
                }
            } catch (RuntimeException e) {
                log.error("Daily job step {} failed for gym {}", name(), gymId, e);
                failed++;
                addError(errors, gymId, e);
            }
        }
        return new StepResult(name(), ids.size(), changed, skipped, failed, List.copyOf(errors));
    }

    private static void addError(List<String> errors, Long gymId, Exception e) {
        if (errors.size() < StepResult.MAX_ERRORS) {
            errors.add("gym " + gymId + ": " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
