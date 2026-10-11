package com.pulseport.gym;

import com.pulseport.audit.AuditService;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.security.GymStatusCache;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The only place that changes {@code gyms.status} (D10). Applies the {@link GymAction} transition
 * table, sets lifecycle timestamps, evicts the gym status cache and writes the audit row, all in
 * the caller's transaction.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GymStatusService {

    public static final String AUDIT_TARGET_TYPE = "GYM";

    private final GymRepository gymRepository;
    private final GymStatusCache gymStatusCache;
    private final AuditService auditService;
    private final Clock clock;
    private final NotificationService notificationService;

    @Transactional
    public Gym transition(Long gymId, GymAction action, String reason) {
        return transition(gymId, action, reason, Map.of());
    }

    /**
     * @param extraDetails additional audit context (e.g. plan id, generated codes)
     * @throws BusinessException NOT_FOUND if the gym does not exist; INVALID_STATUS_TRANSITION if the
     *                           action is not allowed from the current status; VALIDATION_ERROR if a
     *                           required reason is missing
     */
    @Transactional
    public Gym transition(Long gymId, GymAction action, String reason, Map<String, Object> extraDetails) {
        if (action.systemOnly() && TenantContext.getRole() != null) {
            throw new IllegalStateException(action + " may only be performed by the daily job");
        }
        if (action.reasonRequired() && (reason == null || reason.isBlank())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "A reason is required to " + describe(action));
        }

        Gym gym = gymRepository.findByIdForUpdate(gymId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));

        GymStatus from = gym.getStatus();
        if (!action.isAllowedFrom(from)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot %s a gym that is %s".formatted(describe(action), from));
        }

        applyLifecycleTimestamps(gym, action, reason, Instant.now(clock));
        gym.setStatus(action.target());
        gymRepository.save(gym);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("from", from.name());
        details.put("to", action.target().name());
        if (reason != null && !reason.isBlank()) {
            details.put("reason", reason.trim());
        }
        details.putAll(extraDetails);
        auditService.record(action.auditAction(), AUDIT_TARGET_TYPE, gym.getId(), gym.getId(), details);

        notifyOwner(gym, from, action);
        evictAfterCommit(gym.getId());
        log.info("Gym {} status {} -> {} ({})", gym.getId(), from, action.target(), action);
        return gym;
    }

    /**
     * Tells the gym owner (spec Appendix C). Approval and rejection are in-app only (their own
     * emails go out from GymDecisionEvents); grace, hold, block, deletion and reactivation also email.
     * One notification per gym, status and day.
     */
    private void notifyOwner(Gym gym, GymStatus from, GymAction action) {
        String day = String.valueOf(LocalDate.now(clock).toEpochDay());
        String key = "GYM_STATUS_CHANGED:" + gym.getId() + ":" + action.target() + ":" + day;
        switch (action.target()) {
            case ACTIVE -> {
                if (from == GymStatus.PENDING) {
                    notificationService.notifyOwner(gym.getId(), NotificationType.GYM_APPROVED, "Your gym is approved",
                            gym.getName() + " is now live on PulsePort.", "GYM_APPROVED:" + gym.getId(), false);
                } else {
                    notificationService.notifyOwner(gym.getId(), NotificationType.GYM_STATUS_CHANGED, "Service restored",
                            gym.getName() + " is active again.", key, true);
                }
            }
            case REJECTED -> notificationService.notifyOwner(gym.getId(), NotificationType.GYM_REJECTED,
                    "Registration not approved", "The registration of " + gym.getName() + " was not approved. Reason: "
                            + gym.getRejectionReason(), "GYM_REJECTED:" + gym.getId(), false);
            case GRACE -> notificationService.notifyOwner(gym.getId(), NotificationType.GYM_STATUS_CHANGED, "Subscription expired",
                    "The PulsePort subscription of " + gym.getName() + " has expired. Service continues during the grace "
                            + "period; renew to avoid interruption.", key, true);
            case ON_HOLD -> notificationService.notifyOwner(gym.getId(), NotificationType.GYM_STATUS_CHANGED, "Service on hold",
                    gym.getName() + " has been put on hold. Contact PulsePort for details.", key, true);
            case BLOCKED -> notificationService.notifyOwner(gym.getId(), NotificationType.GYM_STATUS_CHANGED, "Service blocked",
                    gym.getName() + " is blocked. Members and staff cannot use PulsePort until it is renewed or reactivated.",
                    key, true);
            case DELETION_SCHEDULED -> notificationService.notifyOwner(gym.getId(), NotificationType.GYM_STATUS_CHANGED,
                    "Deletion scheduled", "The data of " + gym.getName() + " is scheduled for deletion. Contact PulsePort to stop it.",
                    key, true);
            default -> {
                // PENDING and DELETED: nobody to tell
            }
        }
    }

    private static void applyLifecycleTimestamps(Gym gym, GymAction action, String reason, Instant now) {
        switch (action) {
            case APPROVE -> gym.setApprovedAt(now);
            case REJECT -> gym.setRejectionReason(reason.trim());
            case BLOCK, END_GRACE -> gym.setBlockedAt(now);
            case SCHEDULE_DELETION -> gym.setDeletionScheduledAt(now);
            case CANCEL_DELETION -> gym.setDeletionScheduledAt(null);
            case DELETE -> gym.setDeletedAt(now);
            default -> { /* no timestamp for this action */ }
        }
    }

    /**
     * Evict now, and again after commit: a request that reads the gym between the two would
     * otherwise cache the old status for the cache TTL.
     */
    private void evictAfterCommit(Long gymId) {
        gymStatusCache.evict(gymId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    gymStatusCache.evict(gymId);
                }
            });
        }
    }

    private static String describe(GymAction action) {
        return action.name().toLowerCase().replace('_', ' ');
    }
}
