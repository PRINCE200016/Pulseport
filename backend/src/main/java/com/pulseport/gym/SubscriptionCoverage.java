package com.pulseport.gym;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * A gym's paid coverage on a given day, derived from its ACTIVE subscriptions.
 *
 * @param current   the period covering {@code today}; if none covers today (e.g. the gym is in
 *                  grace), the most recent period that has ended; null if the gym has none
 * @param upcoming  the earliest period that starts after today (an early renewal), or null
 * @param paidUntil the last day of paid coverage across all ACTIVE periods, or null
 */
public record SubscriptionCoverage(GymSubscription current, GymSubscription upcoming, LocalDate paidUntil) {

    public static SubscriptionCoverage of(List<GymSubscription> activeSubscriptions, LocalDate today) {
        GymSubscription covering = activeSubscriptions.stream()
                .filter(s -> !s.getStartDate().isAfter(today) && !s.getEndDate().isBefore(today))
                .max(Comparator.comparing(GymSubscription::getStartDate))
                .orElse(null);
        if (covering == null) {
            covering = activeSubscriptions.stream()
                    .filter(s -> s.getEndDate().isBefore(today))
                    .max(Comparator.comparing(GymSubscription::getEndDate))
                    .orElse(null);
        }
        GymSubscription upcoming = activeSubscriptions.stream()
                .filter(s -> s.getStartDate().isAfter(today))
                .min(Comparator.comparing(GymSubscription::getStartDate))
                .orElse(null);
        LocalDate paidUntil = activeSubscriptions.stream()
                .map(GymSubscription::getEndDate)
                .max(Comparator.naturalOrder())
                .orElse(null);
        return new SubscriptionCoverage(covering, upcoming, paidUntil);
    }
}
