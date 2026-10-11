package com.pulseport.dashboard;

import java.time.LocalDate;
import java.util.List;

/**
 * The Gym Owner / Branch Admin dashboard (M4.3). branchId is null when the owner looks at the
 * whole gym; branches has one comparison row per branch in that case, and is empty otherwise.
 */
public record ManageDashboardDto(LocalDate date, Long branchId, String branchName, long activeMembers, long pendingApprovals,
                                 long renewalsDueToday, long renewalsDueThisWeek, long expiredThisMonth,
                                 long newMembersThisMonth, long loggedToday, List<TrendPoint> activityTrend,
                                 List<BranchRow> branches) {

    /** Members who logged anything on the day. */
    public record TrendPoint(LocalDate date, long membersLogged) {}

    public record BranchRow(Long branchId, String branchName, String status, long activeMembers, long pendingApprovals,
                            long renewalsDueThisWeek, long loggedToday) {}
}
