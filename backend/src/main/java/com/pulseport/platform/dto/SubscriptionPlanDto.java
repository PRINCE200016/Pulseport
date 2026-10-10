package com.pulseport.platform.dto;

import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;

import java.math.BigDecimal;
import java.time.Instant;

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
        boolean active,
        Instant createdAt
) {
    public static SubscriptionPlanDto from(SubscriptionPlan plan) {
        return new SubscriptionPlanDto(plan.getId(), plan.getName(), plan.getBillingCycle(), plan.getPrice(),
                plan.getMaxBranches(), plan.getMaxMembers(), Boolean.TRUE.equals(plan.getAiBuddyEnabled()),
                plan.getAiDailyLimitPerMember(), Boolean.TRUE.equals(plan.getIsActive()), plan.getCreatedAt());
    }
}
