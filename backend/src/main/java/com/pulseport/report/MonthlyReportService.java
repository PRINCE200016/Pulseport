package com.pulseport.report;

import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.money.MoneyService;
import com.pulseport.money.dto.MoneyDtos.BranchTotal;
import com.pulseport.money.dto.MoneyDtos.MonthMoney;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The figures of the owner's monthly report (D84) for one month of the caller's gym: money (with
 * expenses and profit when any were recorded), new members, renewals due and done, and attendance,
 * for the gym and per branch. Runs in the owner's tenant context (the daily job sets it per gym).
 */
@Service
@RequiredArgsConstructor
public class MonthlyReportService {

    private final MoneyService moneyService;
    private final MemberMembershipRepository membershipRepository;
    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;

    /** One branch's line; collected and expenses as on the money dashboard (the branch's own expenses). */
    public record BranchLine(String name, BigDecimal collected, BigDecimal expenses, long visits, long newMembers) {}

    /** hasExpenses: expenses were recorded in the month, so expenses and profit are shown. */
    public record Report(String gymName, YearMonth month, MonthMoney money, boolean hasExpenses, long newMembers, long activeMembers,
                         long renewalsDue, long renewalsDone, long visits, long visitingMembers, List<BranchLine> branches) {}

    @Transactional(readOnly = true)
    public Report build(YearMonth month) {
        Gym gym = gymRepository.findById(TenantContext.getGymId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        ZoneId zone = ZoneId.of(gym.getTimezone());
        Instant from = month.atDay(1).atStartOfDay(zone).toInstant();
        Instant to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant();
        MonthMoney money = moneyService.monthMoney(month);

        Map<Long, long[]> visitsByBranch = new HashMap<>();
        for (Object[] row : attendanceRepository.countVisitsByBranch(gym.getId(), from, to)) {
            visitsByBranch.put(((Number) row[0]).longValue(), new long[] {((Number) row[1]).longValue(), ((Number) row[2]).longValue()});
        }
        Map<Long, BranchTotal> totals = new HashMap<>();
        money.branches().forEach(b -> totals.put(b.branchId(), b));
        List<BranchLine> branches = branchRepository.findAll(Sort.by("id")).stream().map((Branch b) -> {
            BranchTotal t = totals.get(b.getId());
            long[] v = visitsByBranch.getOrDefault(b.getId(), new long[2]);
            return new BranchLine(b.getName(), t == null ? BigDecimal.ZERO : t.total(), t == null ? BigDecimal.ZERO : t.expenses(), v[0],
                    userRepository.countMembersApprovedBetween(from, to, b.getId()));
        }).toList();

        return new Report(gym.getName(), month, money, money.expenses().signum() > 0,
                userRepository.countMembersApprovedBetween(from, to, null), userRepository.countMembers("ACTIVE", null),
                membershipRepository.countMembersEndedBetween(month.atDay(1), month.atEndOfMonth()),
                membershipRepository.countMembersRenewedBetween(month.atDay(1), month.atEndOfMonth()),
                visitsByBranch.values().stream().mapToLong(v -> v[0]).sum(),
                attendanceRepository.countMembersCheckedIn(gym.getId(), null, from, to), branches);
    }
}
