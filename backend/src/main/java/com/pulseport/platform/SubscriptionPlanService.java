package com.pulseport.platform;

import com.pulseport.audit.Audited;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PlanBenefits;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.dto.SubscriptionPlanDto;
import com.pulseport.platform.dto.SubscriptionPlanRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Plans the platform sells to gyms (spec 3.1). Every change is audited. */
@Service
@RequiredArgsConstructor
public class SubscriptionPlanService {

    public static final String AUDIT_TARGET_TYPE = "SUBSCRIPTION_PLAN";

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final BranchRepository branchRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<SubscriptionPlanDto> list(Boolean active, Pageable pageable) {
        Page<SubscriptionPlan> page = active == null
                ? subscriptionPlanRepository.findAll(pageable)
                : subscriptionPlanRepository.findByIsActive(active, pageable);
        return PageResponse.from(page, page.getContent().stream().map(SubscriptionPlanDto::from).toList());
    }

    @Transactional
    @Audited(action = "PLAN_CREATED", targetType = AUDIT_TARGET_TYPE, targetId = "#result.id()",
            details = "{name: #request.name(), billingCycle: #request.billingCycle().name(), price: #request.price()}")
    public SubscriptionPlanDto create(SubscriptionPlanRequest request) {
        String name = request.name().trim();
        if (subscriptionPlanRepository.existsByNameIgnoreCase(name)) {
            throw duplicateName();
        }
        SubscriptionPlan plan = SubscriptionPlan.builder().createdAt(Instant.now(clock)).build();
        apply(plan, request, name);
        return SubscriptionPlanDto.from(subscriptionPlanRepository.save(plan));
    }

    /**
     * Updates a plan. Changes apply to every gym on the plan, so lowering max_branches below the
     * active branch count of a gym currently on the plan is refused with PLAN_LIMIT_REACHED.
     */
    @Transactional
    @Audited(action = "PLAN_UPDATED", targetType = AUDIT_TARGET_TYPE, targetId = "#id",
            details = "{name: #request.name(), billingCycle: #request.billingCycle().name(), price: #request.price(), "
                    + "maxBranches: #request.maxBranches(), maxMembers: #request.maxMembers()}")
    public SubscriptionPlanDto update(Long id, SubscriptionPlanRequest request) {
        SubscriptionPlan plan = find(id);
        String name = request.name().trim();
        if (subscriptionPlanRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw duplicateName();
        }
        if (request.maxBranches() < plan.getMaxBranches()) {
            long highestUsage = highestActiveBranchCountOnPlan(id);
            if (highestUsage > request.maxBranches()) {
                throw new BusinessException(ErrorCode.PLAN_LIMIT_REACHED,
                        "A gym on this plan already has %d active branches; the limit cannot go below that"
                                .formatted(highestUsage),
                        List.of(new ApiResponse.FieldErrorItem("maxBranches", "Below current usage")));
            }
        }
        apply(plan, request, name);
        return SubscriptionPlanDto.from(subscriptionPlanRepository.save(plan));
    }

    @Transactional
    @Audited(action = "PLAN_STATUS_CHANGED", targetType = AUDIT_TARGET_TYPE, targetId = "#id",
            details = "{active: #active}")
    public SubscriptionPlanDto setActive(Long id, boolean active) {
        SubscriptionPlan plan = find(id);
        plan.setIsActive(active);
        return SubscriptionPlanDto.from(subscriptionPlanRepository.save(plan));
    }

    /**
     * The plan to assign to a gym. Unknown or inactive plans are a 400 VALIDATION_ERROR on planId,
     * because the plan is a value in the request body.
     */
    @Transactional(readOnly = true)
    public SubscriptionPlan requireAssignable(Long planId) {
        SubscriptionPlan plan = subscriptionPlanRepository.findById(planId).orElse(null);
        if (plan == null) {
            throw planError("Plan not found");
        }
        if (!Boolean.TRUE.equals(plan.getIsActive())) {
            throw planError("Plan is inactive and cannot be assigned");
        }
        return plan;
    }

    private static BusinessException planError(String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message,
                List.of(new ApiResponse.FieldErrorItem("planId", message)));
    }

    private long highestActiveBranchCountOnPlan(Long planId) {
        return gymSubscriptionRepository
                .findGymIdsWithCurrentPlan(planId, SubscriptionStatus.ACTIVE, PlatformTime.today(clock)).stream()
                .mapToLong(gymId -> branchRepository.countByGymIdAndStatus(gymId, BranchStatus.ACTIVE))
                .max().orElse(0);
    }

    private static void apply(SubscriptionPlan plan, SubscriptionPlanRequest request, String name) {
        plan.setName(name);
        plan.setBillingCycle(request.billingCycle());
        plan.setPrice(request.price());
        plan.setMaxBranches(request.maxBranches());
        plan.setMaxMembers(request.maxMembers());
        plan.setAiBuddyEnabled(request.aiBuddyEnabled());
        plan.setAiDailyLimitPerMember(request.aiDailyLimitPerMember());
        plan.setDescription(PlanBenefits.description(request.description()));
        plan.setBenefits(PlanBenefits.normalise(request.benefits()));
        if (request.features() != null) {
            plan.setFeatures(new ArrayList<>(PlanFeature.codes(request.features())));
        }
    }

    private SubscriptionPlan find(Long id) {
        return subscriptionPlanRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Plan not found"));
    }

    private static BusinessException duplicateName() {
        return new BusinessException(ErrorCode.DUPLICATE, "A plan with this name already exists",
                List.of(new ApiResponse.FieldErrorItem("name", "Name is already used")));
    }
}
