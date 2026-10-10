package com.pulseport.gym;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Subscription dates (D11): MONTHLY ends at start + 1 month - 1 day, YEARLY at start + 1 year - 1 day;
 * the grace period ends {@code graceDays} after the end date. Both end dates are inclusive.
 */
public record SubscriptionPeriod(LocalDate startDate, LocalDate endDate, LocalDate graceEndDate) {

    public static SubscriptionPeriod of(LocalDate startDate, String billingCycle, int graceDays) {
        if (startDate == null) {
            throw new IllegalArgumentException("startDate is required");
        }
        if (graceDays < 0) {
            throw new IllegalArgumentException("graceDays must not be negative");
        }
        LocalDate endDate = switch (billingCycle == null ? "" : billingCycle.toUpperCase(Locale.ROOT)) {
            case "MONTHLY" -> startDate.plusMonths(1).minusDays(1);
            case "YEARLY" -> startDate.plusYears(1).minusDays(1);
            default -> throw new IllegalArgumentException("Unknown billing cycle: " + billingCycle);
        };
        return new SubscriptionPeriod(startDate, endDate, endDate.plusDays(graceDays));
    }
}
