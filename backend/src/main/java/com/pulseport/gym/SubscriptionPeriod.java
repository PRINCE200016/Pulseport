package com.pulseport.gym;

import com.pulseport.platform.BillingCycle;

import java.time.LocalDate;

/**
 * Subscription dates (D11): MONTHLY ends at start + 1 month - 1 day, YEARLY at start + 1 year - 1 day;
 * the grace period ends {@code graceDays} after the end date. Both end dates are inclusive.
 */
public record SubscriptionPeriod(LocalDate startDate, LocalDate endDate, LocalDate graceEndDate) {

    public static SubscriptionPeriod of(LocalDate startDate, BillingCycle billingCycle, int graceDays) {
        if (startDate == null || billingCycle == null) {
            throw new IllegalArgumentException("startDate and billingCycle are required");
        }
        if (graceDays < 0) {
            throw new IllegalArgumentException("graceDays must not be negative");
        }
        LocalDate endDate = switch (billingCycle) {
            case MONTHLY -> startDate.plusMonths(1).minusDays(1);
            case YEARLY -> startDate.plusYears(1).minusDays(1);
        };
        return new SubscriptionPeriod(startDate, endDate, endDate.plusDays(graceDays));
    }
}
