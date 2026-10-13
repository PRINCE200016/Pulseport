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
 * @param activeMembers         ACTIVE members across all gyms except DELETED and REJECTED (M6.1)
 * @param revenueByMonth        payments recorded per month for the last 12 months, oldest first, zero
 *                              months included; pricing is per gym (D37), so this is the sum of all gyms' payments
 * @param aiUsage               Pulse Buddy calls today against the platform cap, and the last 30 days
 */
public record PlatformDashboardDto(
        Map<GymStatus, Long> gymsByStatus,
        long totalGyms,
        long pendingRequests,
        Revenue revenue,
        long renewalsDueIn15Days,
        LocalDate asOf,
        long inactiveGyms,
        List<InactiveGym> inactiveGymList,
        long activeMembers,
        List<MonthRevenue> revenueByMonth,
        AiUsage aiUsage
) {
    public record Revenue(BigDecimal thisMonth, BigDecimal thisYear, String currency) {}

    /** {@code month} as yyyy-MM in India time. */
    public record MonthRevenue(String month, BigDecimal amount) {}

    /**
     * @param today           successful AI calls today (chat and weekly recaps), the figure the cap uses
     * @param globalDailyCap  platform-wide daily limit (AI_GLOBAL_DAILY_CAP); beyond it members get template replies
     * @param last30Days      chat requests in the last 30 days, today included
     * @param membersLast30Days members who chatted with the AI in the last 30 days
     */
    public record AiUsage(long today, int globalDailyCap, long last30Days, long membersLast30Days) {}

    /** An ACTIVE or GRACE gym where nobody logged in for 14 days; lastLoginAt null when never. */
    public record InactiveGym(Long id, String gymCode, String name, Instant lastLoginAt) {}
}
