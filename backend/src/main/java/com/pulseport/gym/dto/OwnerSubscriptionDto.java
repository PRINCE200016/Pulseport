package com.pulseport.gym.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.PlanFeature;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The Gym Owner's view of their PulsePort subscription (spec 9.6, "My subscription"). Each period
 * shows the amount paid and the payment date (the owner's receipt); internal payment notes are
 * never included.
 *
 * @param plan          plan of the current period; null if the gym has no subscription
 * @param current       period covering today, or the most recently ended one during grace
 * @param subscriptions every subscription of the gym, newest period first
 */
public record OwnerSubscriptionDto(
        String gymCode,
        String gymName,
        GymStatus gymStatus,
        Plan plan,
        Period current,
        Period upcoming,
        LocalDate paidUntil,
        Usage usage,
        List<Period> subscriptions
) {

    public record Plan(String name, BillingCycle billingCycle, BigDecimal price, Integer maxBranches,
                       Integer maxMembers, boolean aiBuddyEnabled, Integer aiDailyLimitPerMember,
                       String description, List<String> benefits, List<PlanFeature> features) {}

    /**
     * @param daysLeft to the end date; negative once it has passed
     * @param paidOn   date the payment was recorded, in the gym's time zone
     */
    public record Period(Long id, String planName, LocalDate startDate, LocalDate endDate, LocalDate graceEndDate,
                         SubscriptionStatus status, long daysLeft, BigDecimal amountPaid, LocalDate paidOn) {}

    /** Max values are null without a plan; maxMembers is null for unlimited. */
    @Schema(name = "OwnerUsage")
    public record Usage(long branchesUsed, Integer branchesMax, long membersUsed, Integer membersMax) {}
}
