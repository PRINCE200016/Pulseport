package com.pulseport.platform.dto;

import com.pulseport.gym.GymStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Platform Admin dashboard (spec 9.5).
 *
 * @param gymsByStatus          every status, including zero counts
 * @param totalGyms             all gyms except DELETED and REJECTED
 * @param pendingRequests       gyms awaiting approval
 * @param revenue               offline payments recorded this month and year (India time)
 * @param renewalsDueIn15Days   same rule as GET /platform/renewals-due?days=15
 * @param asOf                  the platform date the figures refer to
 */
public record PlatformDashboardDto(
        Map<GymStatus, Long> gymsByStatus,
        long totalGyms,
        long pendingRequests,
        Revenue revenue,
        long renewalsDueIn15Days,
        LocalDate asOf,
        long inactiveGyms,
        List<InactiveGym> inactiveGymList
) {
    public record Revenue(BigDecimal thisMonth, BigDecimal thisYear, String currency) {}

    /** An ACTIVE or GRACE gym where nobody logged in for 14 days; lastLoginAt null when never. */
    public record InactiveGym(Long id, String gymCode, String name, Instant lastLoginAt) {}
}
