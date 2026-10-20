package com.pulseport.membership;

import com.pulseport.audit.Audited;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PlanBenefits;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.BranchStatus;
import com.pulseport.membership.dto.CreateMembershipPlanRequest;
import com.pulseport.membership.dto.MembershipPlanDto;
import com.pulseport.membership.dto.UpdateMembershipPlanRequest;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Membership plans of the caller's gym (BR-10). The Gym Owner manages them; Branch Admins read the
 * plans valid at their branch (their branch's SINGLE_BRANCH plans and all ALL_BRANCHES plans), which
 * the Hibernate branch filter enforces for lists and {@link #scopedPlan} for single plans.
 */
@Service
@RequiredArgsConstructor
public class MembershipPlanService {

    private static final String AUDIT_TARGET = "MEMBERSHIP_PLAN";

    private final MembershipPlanRepository planRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    /**
     * @param branchId optional: only plans valid at that branch (its own plans and gym-wide plans)
     * @param accessType optional filter
     * @param active optional filter
     */
    @Transactional(readOnly = true)
    public PageResponse<MembershipPlanDto> list(Long branchId, AccessType accessType, Boolean active, Pageable pageable) {
        Specification<MembershipPlan> spec = Specification.where(null);
        if (branchId != null) {
            spec = spec.and((root, query, cb) -> cb.or(cb.equal(root.get("branchId"), branchId), cb.isNull(root.get("branchId"))));
        }
        if (accessType != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("accessType"), accessType));
        }
        if (active != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("active"), active));
        }
        Page<MembershipPlan> page = planRepository.findAll(spec, pageable);
        Map<Long, String> branchNames = branchNames(page.getContent());
        return PageResponse.from(page, page.getContent().stream()
                .map(p -> MembershipPlanDto.from(p, branchNames.get(p.getBranchId()))).toList());
    }

    @Transactional
    @Audited(action = "MEMBERSHIP_PLAN_CREATED", targetType = AUDIT_TARGET, targetId = "#result.id()", gymId = "#result.gymId()",
            details = "{name: #result.name(), accessType: #result.accessType().name(), branchId: #result.branchId(), "
                    + "durationDays: #result.durationDays(), price: #result.price()}")
    public MembershipPlanDto create(CreateMembershipPlanRequest request) {
        Long gymId = TenantContext.getGymId();
        Branch branch = null;
        if (request.accessType() == AccessType.SINGLE_BRANCH) {
            if (request.branchId() == null) {
                throw fieldError("branchId", "A single-branch plan needs a branch");
            }
            branch = branchService.scopedBranch(request.branchId());
            if (branch.getStatus() != BranchStatus.ACTIVE) {
                throw fieldError("branchId", "Choose an active branch");
            }
        } else if (request.branchId() != null) {
            throw fieldError("branchId", "An all-branches plan must not have a branch");
        }
        String name = request.name().trim();
        requireUniqueName(name, branch == null ? null : branch.getId(), null);
        MembershipPlan plan = MembershipPlan.builder()
                .gymId(gymId)
                .branchId(branch == null ? null : branch.getId())
                .accessType(request.accessType())
                .name(name)
                .durationDays(request.durationDays())
                .price(request.price())
                .description(PlanBenefits.description(request.description()))
                .benefits(PlanBenefits.normalise(request.benefits()))
                .active(true)
                .createdAt(Instant.now(clock))
                .build();
        return MembershipPlanDto.from(save(plan), branch == null ? null : branch.getName());
    }

    @Transactional
    @Audited(action = "MEMBERSHIP_PLAN_UPDATED", targetType = AUDIT_TARGET, targetId = "#id", gymId = "#result.gymId()",
            details = "{name: #request.name(), durationDays: #request.durationDays(), price: #request.price()}")
    public MembershipPlanDto update(Long id, UpdateMembershipPlanRequest request) {
        MembershipPlan plan = scopedPlan(id);
        String name = request.name().trim();
        requireUniqueName(name, plan.getBranchId(), plan.getId());
        plan.setName(name);
        plan.setDurationDays(request.durationDays());
        plan.setPrice(request.price());
        plan.setDescription(PlanBenefits.description(request.description()));
        plan.setBenefits(PlanBenefits.normalise(request.benefits()));
        plan.setUpdatedAt(Instant.now(clock));
        return toDto(save(plan));
    }

    @Transactional
    @Audited(action = "MEMBERSHIP_PLAN_STATUS_CHANGED", targetType = AUDIT_TARGET, targetId = "#id", gymId = "#result.gymId()",
            details = "{active: #active}")
    public MembershipPlanDto setActive(Long id, boolean active) {
        MembershipPlan plan = scopedPlan(id);
        plan.setActive(active);
        plan.setUpdatedAt(Instant.now(clock));
        return toDto(planRepository.save(plan));
    }

    /**
     * The plan if the caller may see it: any plan of their gym for a Gym Owner; for a Branch Admin
     * only their branch's plans and gym-wide plans. Otherwise 404.
     */
    @Transactional(readOnly = true)
    public MembershipPlan scopedPlan(Long id) {
        MembershipPlan plan = planRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Membership plan not found"));
        tenantGuard.checkGymScope(plan.getGymId());
        if (TenantContext.getRole() == Role.BRANCH_ADMIN && plan.getBranchId() != null
                && !Objects.equals(plan.getBranchId(), TenantContext.getBranchId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Membership plan not found");
        }
        return plan;
    }

    /**
     * A plan that can be assigned to a member of {@code branchId}: of the caller's gym, active, and
     * either gym-wide or for that branch. A plan in the request body that fails this is a 400
     * VALIDATION_ERROR on planId.
     */
    @Transactional(readOnly = true)
    public MembershipPlan requireAssignable(Long planId, Long branchId) {
        MembershipPlan plan = planRepository.findById(planId).orElse(null);
        if (plan == null || !Objects.equals(plan.getGymId(), TenantContext.getGymId())) {
            throw fieldError("planId", "Membership plan not found");
        }
        if (!Boolean.TRUE.equals(plan.getActive())) {
            throw fieldError("planId", "Membership plan is inactive and cannot be assigned");
        }
        if (plan.getAccessType() == AccessType.SINGLE_BRANCH && !Objects.equals(plan.getBranchId(), branchId)) {
            throw fieldError("planId", "This plan is valid only at another branch");
        }
        return plan;
    }

    private void requireUniqueName(String name, Long branchId, Long excludeId) {
        Specification<MembershipPlan> spec = (root, query, cb) -> cb.and(
                cb.equal(cb.lower(root.get("name")), name.toLowerCase()),
                branchId == null ? cb.isNull(root.get("branchId")) : cb.equal(root.get("branchId"), branchId),
                excludeId == null ? cb.conjunction() : cb.notEqual(root.get("id"), excludeId));
        if (planRepository.count(spec) > 0) {
            throw duplicateName();
        }
    }

    private MembershipPlan save(MembershipPlan plan) {
        try {
            return planRepository.saveAndFlush(plan);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with another plan of the same name (uq_membership_plans_scope_name)
            throw duplicateName();
        }
    }

    private MembershipPlanDto toDto(MembershipPlan plan) {
        String branchName = plan.getBranchId() == null ? null
                : branchRepository.findById(plan.getBranchId()).map(Branch::getName).orElse(null);
        return MembershipPlanDto.from(plan, branchName);
    }

    private Map<Long, String> branchNames(List<MembershipPlan> plans) {
        List<Long> ids = plans.stream().map(MembershipPlan::getBranchId).filter(Objects::nonNull).distinct().toList();
        return branchRepository.findAllById(ids).stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
    }

    private static BusinessException duplicateName() {
        return new BusinessException(ErrorCode.DUPLICATE, "A plan with this name already exists for the same branch or the whole gym",
                List.of(new ApiResponse.FieldErrorItem("name", "Name is already used")));
    }

    private static BusinessException fieldError(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
