package com.pulseport.membership.dto;

import com.pulseport.common.PlanBenefits;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MembershipPlan;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** A membership plan; branchId and branchName are null for ALL_BRANCHES plans. */
public record MembershipPlanDto(Long id, Long gymId, AccessType accessType, Long branchId, String branchName,
                                String name, int durationDays, BigDecimal price, String description, List<String> benefits, boolean active,
                                Instant createdAt, Instant updatedAt) {

    public static MembershipPlanDto from(MembershipPlan plan, String branchName) {
        return new MembershipPlanDto(plan.getId(), plan.getGymId(), plan.getAccessType(), plan.getBranchId(), branchName,
                plan.getName(), plan.getDurationDays(), plan.getPrice(), plan.getDescription(), PlanBenefits.orEmpty(plan.getBenefits()),
                Boolean.TRUE.equals(plan.getActive()),
                plan.getCreatedAt(), plan.getUpdatedAt());
    }
}
