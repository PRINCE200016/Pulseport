package com.pulseport.registration.dto;

import com.pulseport.common.PlanBenefits;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.PlanFeature;
import com.pulseport.platform.SubscriptionPlan;

import java.math.BigDecimal;
import java.util.List;

/** Subscription plan as shown on the public landing page. */
public record PublicPlanDto(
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
        List<PlanFeature> features
) {
    public static PublicPlanDto from(SubscriptionPlan plan) {
        return new PublicPlanDto(plan.getId(), plan.getName(), plan.getBillingCycle(), plan.getPrice(),
                plan.getMaxBranches(), plan.getMaxMembers(), Boolean.TRUE.equals(plan.getAiBuddyEnabled()),
                plan.getAiDailyLimitPerMember(), plan.getDescription(), PlanBenefits.orEmpty(plan.getBenefits()),
                PlanFeature.parse(plan.getFeatures()));
    }
}
