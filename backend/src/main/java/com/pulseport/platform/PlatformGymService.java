package com.pulseport.platform;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.CodeGenerator;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymAction;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymStatusService;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionPeriod;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.dto.ApproveGymRequest;
import com.pulseport.platform.dto.GymDecisionResponse;
import com.pulseport.platform.dto.GymStatusResponse;
import com.pulseport.platform.dto.ReasonRequest;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Platform Admin decisions on gym registrations (spec 4.1, master plan M1.3a). Status changes go
 * through {@link GymStatusService}, which also writes the single audit row for each decision.
 */
@Service
@RequiredArgsConstructor
public class PlatformGymService {

    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final SubscriptionPlanService subscriptionPlanService;
    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final PlatformSettingsRepository platformSettingsRepository;
    private final GymStatusService gymStatusService;
    private final CodeGenerator codeGenerator;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    /**
     * Issues the gym and first-branch codes, activates gym, branch and owner, and creates the first
     * subscription (D11). All or nothing: any failure rolls everything back.
     */
    @Transactional
    public GymDecisionResponse approve(Long gymId, ApproveGymRequest request) {
        SubscriptionPlan plan = subscriptionPlanService.requireAssignable(request.planId());
        Gym gym = lockPendingGym(gymId, GymAction.APPROVE);
        Instant now = Instant.now(clock);
        Long actorId = TenantContext.getUserId();

        String gymCode = codeGenerator.nextGymCode();
        gym.setGymCode(gymCode);

        Branch firstBranch = firstBranch(gymId);
        String branchCode = codeGenerator.nextBranchCode(gymId, gymCode);
        firstBranch.setBranchCode(branchCode);
        firstBranch.setStatus(BranchStatus.ACTIVE);
        branchRepository.save(firstBranch);

        User owner = owner(gymId);
        owner.setStatus("ACTIVE");
        owner.setApprovedBy(actorId);
        owner.setApprovedAt(now);
        userRepository.save(owner);

        int graceDays = platformSettingsRepository.current().getGracePeriodDays();
        SubscriptionPeriod period = SubscriptionPeriod.of(request.startDate(), plan.getBillingCycle(), graceDays);
        GymSubscription subscription = gymSubscriptionRepository.save(GymSubscription.builder()
                .gymId(gymId)
                .planId(plan.getId())
                .startDate(period.startDate())
                .endDate(period.endDate())
                .graceEndDate(period.graceEndDate())
                .status(SubscriptionStatus.ACTIVE)
                .amountPaid(request.amountPaid())
                .paymentNote(request.paymentNote())
                .createdBy(actorId)
                .createdAt(now)
                .build());

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("gymCode", gymCode);
        details.put("branchCode", branchCode);
        details.put("planId", plan.getId());
        details.put("subscriptionId", subscription.getId());
        details.put("startDate", period.startDate().toString());
        details.put("endDate", period.endDate().toString());
        gymStatusService.transition(gymId, GymAction.APPROVE, null, details);

        eventPublisher.publishEvent(new GymDecisionEvents.GymApproved(owner.getEmail(), owner.getFullName(),
                gym.getName(), gymCode, plan.getName(), period.endDate()));

        return GymDecisionResponse.approved(gym, branchCode,
                GymDecisionResponse.SubscriptionSummary.of(subscription, plan.getName()));
    }

    /** Rejects the registration; the owner account becomes REJECTED with the same reason. */
    @Transactional
    public GymDecisionResponse reject(Long gymId, ReasonRequest request) {
        lockPendingGym(gymId, GymAction.REJECT);
        String reason = request.reason().trim();

        Gym gym = gymStatusService.transition(gymId, GymAction.REJECT, reason);

        User owner = owner(gymId);
        owner.setStatus("REJECTED");
        owner.setRejectionReason(reason);
        userRepository.save(owner);

        eventPublisher.publishEvent(new GymDecisionEvents.GymRejected(owner.getEmail(), owner.getFullName(),
                gym.getName(), reason));
        return GymDecisionResponse.rejected(gym);
    }

    /**
     * Manual hold, block or activate (spec 4.6 side paths). The effect on the gym's users is
     * immediate: GymStatusService evicts the status cache after commit.
     */
    @Transactional
    public GymStatusResponse changeStatus(Long gymId, GymAction action, String reason) {
        if (action == GymAction.ACTIVATE) {
            return activate(gymId, reason);
        }
        if (action != GymAction.HOLD && action != GymAction.BLOCK) {
            throw new IllegalArgumentException("Not a manual status action: " + action);
        }
        return GymStatusResponse.from(gymStatusService.transition(gymId, action, reason));
    }

    /**
     * Activation lands on the status the gym's coverage allows (same rules as the daily job):
     * ACTIVE while an ACTIVE subscription still covers today, GRACE while today is within a grace
     * period, otherwise 422 because only a renewal can restore service.
     */
    private GymStatusResponse activate(Long gymId, String note) {
        Gym gym = gymRepository.findByIdForUpdate(gymId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        if (gym.getStatus() != GymStatus.ACTIVE && !GymAction.ACTIVATE.isAllowedFrom(gym.getStatus())) {
            // e.g. PENDING (approve instead) or REJECTED: say so, rather than talk about coverage
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Cannot activate a gym that is " + gym.getStatus());
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));

        GymAction action;
        if (gymSubscriptionRepository.existsByGymIdAndStatusAndEndDateGreaterThanEqual(
                gymId, SubscriptionStatus.ACTIVE, today)) {
            action = GymAction.ACTIVATE;
        } else if (gymSubscriptionRepository.existsByGymIdAndStatusNotAndGraceEndDateGreaterThanEqual(
                gymId, SubscriptionStatus.CANCELLED, today)) {
            action = GymAction.ACTIVATE_IN_GRACE;
        } else {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Coverage has ended. Record a renewal first.");
        }
        if (gym.getStatus() == action.target()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Gym is already " + gym.getStatus());
        }
        return GymStatusResponse.from(gymStatusService.transition(gymId, action, note));
    }

    /**
     * Locks the gym row and fails fast before any codes are generated. GymStatusService repeats the
     * check under the same lock.
     */
    private Gym lockPendingGym(Long gymId, GymAction action) {
        Gym gym = gymRepository.findByIdForUpdate(gymId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        if (gym.getStatus() != GymStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot %s a gym that is %s".formatted(action.name().toLowerCase(), gym.getStatus()));
        }
        return gym;
    }

    private Branch firstBranch(Long gymId) {
        return branchRepository.findByGymId(gymId).stream()
                .min(Comparator.comparing(Branch::getId))
                .orElseThrow(() -> new IllegalStateException("Gym " + gymId + " has no branch"));
    }

    private User owner(Long gymId) {
        return userRepository.findByGymIdAndRole(gymId, Role.GYM_OWNER)
                .orElseThrow(() -> new IllegalStateException("Gym " + gymId + " has no owner"));
    }
}
