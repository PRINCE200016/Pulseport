package com.pulseport.dashboard;

import com.pulseport.auth.UserRepository;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.member.InactiveMemberService;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Figures for the Gym Owner and Branch Admin dashboard (M4.3). A Branch Admin always gets their own
 * branch; an owner gets the whole gym with per-branch comparison rows, or one branch of the gym.
 * Member figures follow the member's current branch (D5). Dates are in the gym's timezone.
 */
@Service
@RequiredArgsConstructor
public class ManageDashboardService {

    static final int TREND_DAYS = 14;
    static final int WEEK_DAYS = 7;

    private final UserRepository userRepository;
    private final MemberMembershipRepository memberMembershipRepository;
    private final DailyHealthLogRepository dailyHealthLogRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final InactiveMemberService inactiveMemberService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ManageDashboardDto dashboard(Long requestedBranchId) {
        Gym gym = gymRepository.findById(TenantContext.getGymId()).orElseThrow();
        ZoneId zone = ZoneId.of(gym.getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : requestedBranchId;
        Branch branch = branchId == null ? null : branchService.scopedBranch(branchId);

        Counts counts = counts(branchId, today, zone);
        Map<LocalDate, Long> logged = new HashMap<>();
        for (Object[] row : dailyHealthLogRepository.countLoggedMembersPerDay(today.minusDays(TREND_DAYS - 1L), today, branchId)) {
            logged.put((LocalDate) row[0], ((Number) row[1]).longValue());
        }
        List<ManageDashboardDto.TrendPoint> trend = new ArrayList<>();
        for (LocalDate d = today.minusDays(TREND_DAYS - 1L); !d.isAfter(today); d = d.plusDays(1)) {
            trend.add(new ManageDashboardDto.TrendPoint(d, logged.getOrDefault(d, 0L)));
        }

        List<ManageDashboardDto.BranchRow> rows = new ArrayList<>();
        if (branch == null) {
            for (Branch b : branchRepository.findAll(Sort.by("id"))) {
                Counts c = counts(b.getId(), today, zone);
                rows.add(new ManageDashboardDto.BranchRow(b.getId(), b.getName(), b.getStatus().name(), c.active(), c.pending(),
                        c.dueThisWeek(), c.loggedToday()));
            }
        }
        return new ManageDashboardDto(today, branch == null ? null : branch.getId(), branch == null ? null : branch.getName(),
                counts.active(), counts.pending(), counts.dueToday(), counts.dueThisWeek(), counts.lapsedThisMonth(),
                counts.newThisMonth(), counts.loggedToday(), inactiveMemberService.count(branchId, today, zone), trend, rows);
    }

    private record Counts(long active, long pending, long dueToday, long dueThisWeek, long lapsedThisMonth, long newThisMonth,
                          long loggedToday) {}

    private Counts counts(Long branchId, LocalDate today, ZoneId zone) {
        LocalDate monthStart = today.withDayOfMonth(1);
        Instant monthStartInstant = monthStart.atStartOfDay(zone).toInstant();
        long loggedToday = dailyHealthLogRepository.countLoggedMembersPerDay(today, today, branchId).stream()
                .mapToLong(row -> ((Number) row[1]).longValue()).sum();
        long lapsed = monthStart.isBefore(today)
                ? memberMembershipRepository.countLapsed(monthStart, today.minusDays(1), today, branchId) : 0;
        return new Counts(
                userRepository.countMembers("ACTIVE", branchId),
                userRepository.countMembers("PENDING", branchId),
                memberMembershipRepository.countRenewalsDue(today, today, branchId),
                memberMembershipRepository.countRenewalsDue(today, today.plusDays(WEEK_DAYS - 1L), branchId),
                lapsed,
                userRepository.countMembersApprovedSince(monthStartInstant, branchId),
                loggedToday);
    }
}
