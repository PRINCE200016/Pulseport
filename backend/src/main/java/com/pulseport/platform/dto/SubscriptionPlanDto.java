package com.pulseport.platform.dto;

import com.pulseport.common.PlanBenefits;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.PlanFeature;
import com.pulseport.platform.SubscriptionPlan;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Subscription plan as seen by the Platform Admin. */
public record SubscriptionPlanDto(
        Long id,
        String name,
        BillingCycle billingCycle,
        BigDecimal price,
        Integer maxBranches,
        Integer maxMembers,
        boolean aiBuddyEnabled,
        Integer aiDailyLimitPerMember,
        String description,
        List<String> benefits,
        List<PlanFeature> features,
        boolean active,
        Instant createdAt
) {
    public static SubscriptionPlanDto from(SubscriptionPlan plan) {
        return new SubscriptionPlanDto(plan.getId(), plan.getName(), plan.getBillingCycle(), plan.getPrice(),
                plan.getMaxBranches(), plan.getMaxMembers(), Boolean.TRUE.equals(plan.getAiBuddyEnabled()),
                plan.getAiDailyLimitPerMember(), plan.getDescription(), PlanBenefits.orEmpty(plan.getBenefits()), PlanFeature.parse(plan.getFeatures()),
                Boolean.TRUE.equals(plan.getIsActive()), plan.getCreatedAt());
    }
}
