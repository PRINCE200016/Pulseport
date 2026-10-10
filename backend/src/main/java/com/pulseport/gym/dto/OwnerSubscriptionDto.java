package com.pulseport.gym.dto;

import com.pulseport.gym.GymStatus;
import com.pulseport.platform.BillingCycle;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The Gym Owner's view of their PulsePort subscription (spec 9.6, "My subscription"). Internal
 * payment notes are not included.
 *
 * @param plan    plan of the current period; null if the gym has no subscription
 * @param current period covering today, or the most recently ended one during grace
 */
public record OwnerSubscriptionDto(
        String gymCode,
        String gymName,
        GymStatus gymStatus,
        Plan plan,
        Period current,
        Period upcoming,
        LocalDate paidUntil,
        Usage usage
) {

    public record Plan(String name, BillingCycle billingCycle, BigDecimal price, Integer maxBranches,
                       Integer maxMembers, boolean aiBuddyEnabled, Integer aiDailyLimitPerMember) {}

    /** daysLeft counts to the end date and is negative once it has passed. */
    public record Period(String planName, LocalDate startDate, LocalDate endDate, LocalDate graceEndDate, long daysLeft) {}

    /** Max values are null without a plan; maxMembers is null for unlimited. */
    public record Usage(long branchesUsed, Integer branchesMax, long membersUsed, Integer membersMax) {}
}
