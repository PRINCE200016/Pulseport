package com.pulseport.membership;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * A member's coverage on {@code today} from their ACTIVE memberships (cancelled ones never count).
 *
 * @param current   the membership covering today (the latest-starting one), or null
 * @param paidUntil last day of ACTIVE coverage that has not ended yet, or null
 * @param state     ACTIVE, EXPIRING (coverage ends within 7 days) or EXPIRED (nothing covers today)
 */
public record MemberCoverage(MemberMembership current, LocalDate paidUntil, MembershipState state) {

    public static MemberCoverage of(List<MemberMembership> memberships, LocalDate today) {
        List<MemberMembership> active = memberships.stream().filter(m -> m.getStatus() == MembershipStatus.ACTIVE).toList();
        MemberMembership current = active.stream()
                .filter(m -> !m.getStartDate().isAfter(today) && !m.getEndDate().isBefore(today))
                .max(Comparator.comparing(MemberMembership::getStartDate).thenComparing(MemberMembership::getId))
                .orElse(null);
        LocalDate paidUntil = active.stream().map(MemberMembership::getEndDate).filter(end -> !end.isBefore(today))
                .max(Comparator.naturalOrder()).orElse(null);
        MembershipState state = current == null ? MembershipState.EXPIRED
                : ChronoUnit.DAYS.between(today, paidUntil) < MembershipState.EXPIRING_WITHIN_DAYS
                ? MembershipState.EXPIRING : MembershipState.ACTIVE;
        return new MemberCoverage(current, paidUntil, state);
    }
}
