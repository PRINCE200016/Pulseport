package com.pulseport.platform.dto;

import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One subscription period of a gym, with its plan. */
public record GymSubscriptionDto(
        Long id,
        Long gymId,
        Long planId,
        String planName,
        BillingCycle billingCycle,
        LocalDate startDate,
        LocalDate endDate,
        LocalDate graceEndDate,
        SubscriptionStatus status,
        BigDecimal amountPaid,
        String paymentNote,
        Long createdBy,
        Instant createdAt
) {
    public static GymSubscriptionDto of(GymSubscription s, SubscriptionPlan plan) {
        return new GymSubscriptionDto(s.getId(), s.getGymId(), s.getPlanId(),
                plan != null ? plan.getName() : null, plan != null ? plan.getBillingCycle() : null,
                s.getStartDate(), s.getEndDate(), s.getGraceEndDate(), s.getStatus(),
                s.getAmountPaid(), s.getPaymentNote(), s.getCreatedBy(), s.getCreatedAt());
    }
}
