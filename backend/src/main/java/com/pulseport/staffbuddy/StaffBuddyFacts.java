package com.pulseport.staffbuddy;

import com.pulseport.dashboard.ManageDashboardDto;
import com.pulseport.dashboard.ManageDashboardService;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.platform.PlatformDashboardService;
import com.pulseport.platform.dto.PlatformDashboardDto;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The figures Staff Pulsy may use (D38), computed with the existing dashboard services, so tenant scope
 * is exactly the dashboard's: the platform for the Platform Admin, the owner's gym or one of its branches,
 * and always the Branch Admin's own branch. Only numbers and business names (gym, branch) appear here:
 * never a member's name, phone or email.
 */
@Component
@RequiredArgsConstructor
public class StaffBuddyFacts {

    private final PlatformDashboardService platformDashboardService;
    private final ManageDashboardService manageDashboardService;
    private final GymRepository gymRepository;

    /**
     * @param scopeName   "PulsePort" for the platform, else the gym name, plus " · branch" for one branch
     * @param figures     ordered name=value pairs, in the units given by their names
     * @param branches    per-branch rows when an owner looks at the whole gym (name -> figures)
     * @param counts      how many records each action button would open (0 = nothing to do there)
     */
    public record Facts(Role role, LocalDate today, String scopeName, Long branchId, Map<String, Object> figures,
                        Map<String, Map<String, Object>> branches, Map<StaffBuddyAction, Long> counts) {

        /** The facts as plain lines for the AI prompt. */
        public String asContext() {
            StringBuilder out = new StringBuilder();
            out.append("scope=").append(scopeName).append('\n').append("today=").append(today).append('\n');
            figures.forEach((k, v) -> out.append(k).append('=').append(v).append('\n'));
            branches.forEach((name, row) -> out.append("branch \"").append(name).append("\": ")
                    .append(row.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining(", ")))
                    .append('\n'));
            return out.toString();
        }

        public long count(StaffBuddyAction action) {
            return counts.getOrDefault(action, 0L);
        }
    }

    /** Facts for the caller (role and scope from the JWT); {@code branchId} is honoured for owners only. */
    public Facts build(Long branchId) {
        Role role = TenantContext.getRole();
        return role == Role.PLATFORM_ADMIN ? platform() : gym(role, branchId);
    }

    private Facts platform() {
        PlatformDashboardDto d = platformDashboardService.dashboard();
        Map<GymStatus, Long> byStatus = d.gymsByStatus();
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("gyms_total", d.totalGyms());
        f.put("gyms_active", byStatus.getOrDefault(GymStatus.ACTIVE, 0L));
        f.put("gyms_in_grace", byStatus.getOrDefault(GymStatus.GRACE, 0L));
        f.put("gyms_on_hold", byStatus.getOrDefault(GymStatus.ON_HOLD, 0L));
        f.put("gyms_blocked", byStatus.getOrDefault(GymStatus.BLOCKED, 0L));
        f.put("gym_requests_pending", d.pendingRequests());
        f.put("gym_renewals_due_in_15_days", d.renewalsDueIn15Days());
        f.put("inactive_gyms_14_days", d.inactiveGyms());
        f.put("inactive_gym_names", d.inactiveGymList().stream().map(PlatformDashboardDto.InactiveGym::name).toList());
        f.put("active_members_all_gyms", d.activeMembers());
        f.put("revenue_this_month_inr", money(d.revenue().thisMonth()));
        f.put("revenue_this_year_inr", money(d.revenue().thisYear()));
        f.put("revenue_by_month_inr", d.revenueByMonth().stream()
                .map(m -> m.month() + ":" + money(m.amount())).collect(Collectors.joining(", ")));
        f.put("member_ai_replies_today", d.aiUsage().today());
        f.put("ai_daily_cap", d.aiUsage().globalDailyCap());
        f.put("member_ai_replies_last_30_days", d.aiUsage().last30Days());

        Map<StaffBuddyAction, Long> counts = new EnumMap<>(StaffBuddyAction.class);
        counts.put(StaffBuddyAction.GYM_REQUESTS, d.pendingRequests());
        counts.put(StaffBuddyAction.PLATFORM_RENEWALS, d.renewalsDueIn15Days());
        counts.put(StaffBuddyAction.GRACE_GYMS, byStatus.getOrDefault(GymStatus.GRACE, 0L));
        counts.put(StaffBuddyAction.BLOCKED_GYMS, byStatus.getOrDefault(GymStatus.BLOCKED, 0L));
        counts.put(StaffBuddyAction.INACTIVE_GYMS, d.inactiveGyms());
        counts.put(StaffBuddyAction.AI_USAGE, d.aiUsage().today());
        return new Facts(Role.PLATFORM_ADMIN, d.asOf(), "PulsePort", null, f, Map.of(), counts);
    }

    private Facts gym(Role role, Long requestedBranchId) {
        ManageDashboardDto d = manageDashboardService.dashboard(role == Role.GYM_OWNER ? requestedBranchId : null);
        String gymName = gymRepository.findById(TenantContext.getGymId()).map(g -> g.getName()).orElse("");
        String scope = d.branchName() == null ? gymName : gymName + " · " + d.branchName();
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("active_members", d.activeMembers());
        f.put("pending_approvals", d.pendingApprovals());
        f.put("renewals_due_today", d.renewalsDueToday());
        f.put("renewals_due_this_week", d.renewalsDueThisWeek());
        f.put("memberships_expired_this_month", d.expiredThisMonth());
        f.put("new_members_this_month", d.newMembersThisMonth());
        f.put("members_logged_today", d.loggedToday());
        f.put("members_inactive_7_days", d.inactiveMembers());
        List<Long> trend = new ArrayList<>();
        d.activityTrend().forEach(p -> trend.add(p.membersLogged()));
        f.put("members_logged_per_day_last_14_days_oldest_first", trend);

        Map<String, Map<String, Object>> branches = new LinkedHashMap<>();
        for (ManageDashboardDto.BranchRow row : d.branches()) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("status", row.status());
            r.put("active_members", row.activeMembers());
            r.put("pending_approvals", row.pendingApprovals());
            r.put("renewals_due_this_week", row.renewalsDueThisWeek());
            r.put("logged_today", row.loggedToday());
            branches.put(row.branchName(), r);
        }

        Map<StaffBuddyAction, Long> counts = new EnumMap<>(StaffBuddyAction.class);
        counts.put(StaffBuddyAction.APPROVALS, d.pendingApprovals());
        counts.put(StaffBuddyAction.RENEWALS, d.renewalsDueThisWeek());
        counts.put(StaffBuddyAction.INACTIVE_MEMBERS, d.inactiveMembers());
        counts.put(StaffBuddyAction.MEMBERS, d.activeMembers());
        return new Facts(role, d.date(), scope, d.branchId(), f, branches, counts);
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "0" : amount.stripTrailingZeros().toPlainString();
    }
}
