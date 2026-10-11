package com.pulseport.platform;

import com.pulseport.audit.Audited;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.RenewalDueRow;
import com.pulseport.platform.dto.RenewalDueDto;
import org.springframework.data.domain.PageRequest;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymAction;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymStatusService;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionPeriod;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.dto.GymSubscriptionDto;
import com.pulseport.platform.dto.RecordSubscriptionRequest;
import com.pulseport.platform.dto.RecordSubscriptionResponse;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Subscription history and offline renewals recorded by the Platform Admin (spec 4.6, D11).
 */
@Service
@RequiredArgsConstructor
public class GymSubscriptionService {

    /** Gyms that can receive a renewal. PENDING gyms are approved instead; others must be reactivated first. */
    private static final Set<GymStatus> RENEWABLE = EnumSet.of(GymStatus.ACTIVE, GymStatus.GRACE,
            GymStatus.ON_HOLD, GymStatus.BLOCKED);

    static final int MAX_RENEWAL_WINDOW_DAYS = 90;
    /** Gyms that still have service and need a renewal. BLOCKED gyms have already lapsed. */
    private static final Set<GymStatus> RENEWAL_LIST_STATUSES =
            EnumSet.of(GymStatus.ACTIVE, GymStatus.GRACE, GymStatus.ON_HOLD);

    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionPlanService subscriptionPlanService;
    private final PlatformSettingsRepository platformSettingsRepository;
    private final GymStatusService gymStatusService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<GymSubscriptionDto> history(Long gymId, Pageable pageable) {
        if (!gymRepository.existsById(gymId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Gym not found");
        }
        Page<GymSubscription> page = gymSubscriptionRepository.findByGymId(gymId, pageable);
        Map<Long, SubscriptionPlan> plans = subscriptionPlanRepository
                .findAllById(page.getContent().stream().map(GymSubscription::getPlanId).distinct().toList())
                .stream().collect(Collectors.toMap(SubscriptionPlan::getId, Function.identity()));
        return PageResponse.from(page, page.getContent().stream()
                .map(s -> GymSubscriptionDto.of(s, plans.get(s.getPlanId()))).toList());
    }

    /**
     * Records a renewal or plan change paid offline.
     * <ul>
     *   <li>Start date when omitted: the day after the current coverage ends while the gym is still
     *       within grace (early renewal, D11), otherwise today. An explicit start date must not overlap
     *       the current coverage.</li>
     *   <li>A plan whose max_branches is below the gym's active branches: 422 PLAN_LIMIT_REACHED.</li>
     *   <li>A GRACE, ON_HOLD or BLOCKED gym returns to ACTIVE immediately (cache evicted).</li>
     * </ul>
     */
    @Transactional
    @Audited(action = "SUBSCRIPTION_RECORDED", targetType = "GYM_SUBSCRIPTION",
            targetId = "#result.subscription().id()", gymId = "#gymId",
            details = "{planId: #request.planId(), startDate: #result.subscription().startDate().toString(), "
                    + "endDate: #result.subscription().endDate().toString(), amountPaid: #request.amountPaid()}")
    public RecordSubscriptionResponse record(Long gymId, RecordSubscriptionRequest request) {
        Gym gym = gymRepository.findByIdForUpdate(gymId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        if (!RENEWABLE.contains(gym.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot record a subscription for a gym that is " + gym.getStatus());
        }

        SubscriptionPlan plan = subscriptionPlanService.requireAssignable(request.planId());
        long activeBranches = branchRepository.countByGymIdAndStatus(gymId, BranchStatus.ACTIVE);
        if (plan.getMaxBranches() < activeBranches) {
            throw new BusinessException(ErrorCode.PLAN_LIMIT_REACHED,
                    "The gym has %d active branches but this plan allows %d. Deactivate branches or choose a larger plan."
                            .formatted(activeBranches, plan.getMaxBranches()),
                    List.of(new ApiResponse.FieldErrorItem("planId", "Plan allows fewer branches than the gym uses")));
        }

        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        Optional<GymSubscription> current = gymSubscriptionRepository
                .findFirstByGymIdAndStatusOrderByEndDateDescIdDesc(gymId, SubscriptionStatus.ACTIVE);
        LocalDate startDate = resolveStartDate(request.startDate(), current, today);

        SubscriptionPeriod period = SubscriptionPeriod.of(startDate, plan.getBillingCycle(),
                platformSettingsRepository.current().getGracePeriodDays());
        GymSubscription subscription = gymSubscriptionRepository.save(GymSubscription.builder()
                .gymId(gymId)
                .planId(plan.getId())
                .startDate(period.startDate())
                .endDate(period.endDate())
                .graceEndDate(period.graceEndDate())
                .status(SubscriptionStatus.ACTIVE)
                .amountPaid(request.amountPaid())
                .paymentNote(request.paymentNote())
                .createdBy(TenantContext.getUserId())
                .createdAt(Instant.now(clock))
                .build());

        GymStatus statusAfter = gym.getStatus();
        if (statusAfter != GymStatus.ACTIVE) {
            statusAfter = gymStatusService.transition(gymId, GymAction.RENEW, null,
                    Map.of("subscriptionId", subscription.getId())).getStatus();
        }
        return new RecordSubscriptionResponse(GymSubscriptionDto.of(subscription, plan), statusAfter);
    }

    /**
     * Gyms whose latest subscription ends within {@code days} (1..90), soonest first. Covers ACTIVE,
     * GRACE and ON_HOLD gyms; BLOCKED gyms have already lapsed. Client sort parameters are ignored.
     */
    @Transactional(readOnly = true)
    public PageResponse<RenewalDueDto> renewalsDue(int days, Pageable pageable) {
        if (days < 1 || days > MAX_RENEWAL_WINDOW_DAYS) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "days must be between 1 and " + MAX_RENEWAL_WINDOW_DAYS,
                    List.of(new ApiResponse.FieldErrorItem("days", "Must be between 1 and " + MAX_RENEWAL_WINDOW_DAYS)));
        }
        LocalDate today = PlatformTime.today(clock);
        Page<RenewalDueRow> page = gymSubscriptionRepository.findRenewalsDue(SubscriptionStatus.ACTIVE,
                RENEWAL_LIST_STATUSES, today.plusDays(days),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
        return PageResponse.from(page, page.getContent().stream().map(row -> RenewalDueDto.of(row, today)).toList());
    }

    /** Number of gyms the renewals-due list would show for {@code days}. */
    @Transactional(readOnly = true)
    public long countRenewalsDue(int days) {
        return gymSubscriptionRepository.findRenewalsDue(SubscriptionStatus.ACTIVE, RENEWAL_LIST_STATUSES,
                PlatformTime.today(clock).plusDays(days), PageRequest.of(0, 1)).getTotalElements();
    }

    private static LocalDate resolveStartDate(LocalDate requested, Optional<GymSubscription> current, LocalDate today) {
        if (requested != null) {
            if (current.isPresent() && !requested.isAfter(current.get().getEndDate())) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                        "Start date must be after the current subscription end date " + current.get().getEndDate(),
                        List.of(new ApiResponse.FieldErrorItem("startDate", "Overlaps the current subscription")));
            }
            return requested;
        }
        if (current.isPresent() && !today.isAfter(current.get().getGraceEndDate())) {
            return current.get().getEndDate().plusDays(1);
        }
        return today;
    }
}
