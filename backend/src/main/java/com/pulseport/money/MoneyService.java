package com.pulseport.money;

import com.pulseport.audit.Audited;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.money.dto.MoneyDtos.BranchTotal;
import com.pulseport.money.dto.MoneyDtos.CategoryTotal;
import com.pulseport.money.dto.MoneyDtos.MonthMoney;
import com.pulseport.staffattendance.StaffAttendanceService;
import com.pulseport.money.dto.MoneyDtos.Dashboard;
import com.pulseport.money.dto.MoneyDtos.Day;
import com.pulseport.money.dto.MoneyDtos.DuePlan;
import com.pulseport.money.dto.MoneyDtos.Month;
import com.pulseport.money.dto.MoneyDtos.PlanSales;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.TenantContext;
import com.pulseport.training.MemberPtPackage;
import com.pulseport.training.MemberPtPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The Gym Owner's money dashboard (M7.10, feature MONEY_DASHBOARD, D54): what was collected per day,
 * month and branch (membership and PT package amounts as recorded, by the day they were recorded in
 * the gym's time zone, cancelled ones left out), best-selling plans, average revenue per active
 * member, the change against last month and the renewals due in the next 30 days at plan prices.
 * No tables of its own.
 */
@Service
@RequiredArgsConstructor
public class MoneyService {

    static final int TREND_MONTHS = 6;
    static final int DUE_DAYS = 30;
    static final int TOP_PLANS = 10;
    private static final int PAGE = 500;

    private final MoneyQueries moneyQueries;
    private final MemberPtPackageRepository ptRepository;
    private final MemberMembershipRepository membershipRepository;
    private final MembershipPlanRepository planRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final ExpenseRepository expenseRepository;
    private final StaffAttendanceService staffAttendanceService;
    private final Clock clock;

    /** A validated dashboard download: written by {@link MoneyWorkbook}. */
    public record MoneyExport(Long gymId, String gymName, String branchName, String fileName, Dashboard dashboard,
                              List<ExpenseLine> expenses) {}

    /** An expense row of the Expenses sheet (D83); branchName null for gym-wide. */
    public record ExpenseLine(LocalDate date, String branchName, ExpenseCategory category, BigDecimal amount, String note) {}

    /** One recorded amount: the gym-zone day, the amount, the selling branch and the plan (null for PT). */
    private record Sale(LocalDate day, BigDecimal amount, Long branchId, Long planId, boolean pt) {}

    @Transactional(readOnly = true)
    public Dashboard dashboard(YearMonth month, Long branchId) {
        planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.MONEY_DASHBOARD);
        Gym gym = gym();
        ZoneId zone = ZoneId.of(gym.getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        YearMonth current = YearMonth.from(today);
        YearMonth m = month == null ? current : month;
        if (m.isAfter(current)) m = current;
        if (branchId != null) branchService.scopedBranch(branchId);
        LocalDate asOf = m.equals(current) ? today : m.atEndOfMonth();

        YearMonth first = m.minusMonths(TREND_MONTHS - 1L);
        List<Sale> sales = sales(first.atDay(1), m.atEndOfMonth(), zone, branchId);
        Map<YearMonth, List<Sale>> byMonth = sales.stream().collect(Collectors.groupingBy(s -> YearMonth.from(s.day())));
        List<Sale> now = byMonth.getOrDefault(m, List.of());
        List<Sale> previous = byMonth.getOrDefault(m.minusMonths(1), List.of());
        Map<YearMonth, List<Expense>> spentByMonth = expenseRepository.findBetween(first.atDay(1), m.atEndOfMonth(), branchId).stream()
                .collect(Collectors.groupingBy(e -> YearMonth.from(e.getExpenseDate())));
        List<Expense> spent = spentByMonth.getOrDefault(m, List.of());

        List<Day> days = new ArrayList<>();
        Map<LocalDate, List<Sale>> byDay = now.stream().collect(Collectors.groupingBy(Sale::day));
        for (LocalDate d = m.atDay(1); !d.isAfter(asOf); d = d.plusDays(1)) {
            List<Sale> list = byDay.getOrDefault(d, List.of());
            days.add(new Day(d, sum(list, false), sum(list, true), sum(list, null)));
        }
        List<Month> trend = new ArrayList<>();
        for (YearMonth y = first; !y.isAfter(m); y = y.plusMonths(1)) {
            List<Sale> list = byMonth.getOrDefault(y, List.of());
            BigDecimal expenses = spent(spentByMonth.getOrDefault(y, List.of()));
            trend.add(new Month(y.toString(), sum(list, false), sum(list, true), sum(list, null), expenses, sum(list, null).subtract(expenses)));
        }

        BigDecimal total = sum(now, null);
        BigDecimal previousTotal = sum(previous, null);
        int dayOfMonth = asOf.getDayOfMonth();
        BigDecimal previousToDate = sum(previous.stream().filter(s -> s.day().getDayOfMonth() <= dayOfMonth).toList(), null);
        BigDecimal base = m.equals(current) ? previousToDate : previousTotal;
        BigDecimal change = base.signum() == 0 ? null
                : total.subtract(base).multiply(BigDecimal.valueOf(100)).divide(base, 1, RoundingMode.HALF_UP);
        long active = userRepository.countMembers("ACTIVE", branchId);
        BigDecimal average = active == 0 ? BigDecimal.ZERO : total.divide(BigDecimal.valueOf(active), 2, RoundingMode.HALF_UP);

        Map<Long, MembershipPlan> plans = new HashMap<>();
        List<DuePlan> duePlans = duePlans(today, branchId, plans);
        List<PlanSales> planSales = planSales(now, plans);
        BigDecimal expenses = spent(spent);
        List<CategoryTotal> categories = spent.stream().collect(Collectors.groupingBy(Expense::getCategory)).entrySet().stream()
                .map(e -> new CategoryTotal(e.getKey(), spent(e.getValue())))
                .sorted(Comparator.comparing(CategoryTotal::amount).reversed()).toList();
        BigDecimal payrollDue = planFeatureGuard.has(gym.getId(), PlanFeature.STAFF_ATTENDANCE)
                ? staffAttendanceService.payroll(m, branchId).totalDue() : null;
        return new Dashboard(m.toString(), asOf, total, sum(now, false), sum(now, true), now.size(), previousTotal, previousToDate, change,
                active, average, days, trend, branches(now, spent, branchId), planSales,
                duePlans.stream().mapToLong(DuePlan::members).sum(),
                duePlans.stream().map(DuePlan::amount).reduce(BigDecimal.ZERO, BigDecimal::add), duePlans,
                expenses, total.subtract(expenses), branchId != null ? null : spent(spent.stream().filter(e -> e.getBranchId() == null).toList()),
                categories, spent(spent.stream().filter(e -> e.getCategory() == ExpenseCategory.SALARY).toList()), payrollDue);
    }

    /**
     * The whole gym's money for one month (the monthly report, D84): no feature gate, runs in the
     * caller's tenant context.
     */
    @Transactional(readOnly = true)
    public MonthMoney monthMoney(YearMonth month) {
        ZoneId zone = ZoneId.of(gym().getTimezone());
        List<Sale> now = sales(month.atDay(1), month.atEndOfMonth(), zone, null);
        List<Expense> spent = expenseRepository.findBetween(month.atDay(1), month.atEndOfMonth(), null);
        BigDecimal total = sum(now, null);
        BigDecimal expenses = spent(spent);
        return new MonthMoney(sum(now, false), sum(now, true), total, now.size(), expenses, total.subtract(expenses),
                branches(now, spent, null));
    }

    /** Validates and audits a dashboard download before a byte is written. */
    @Transactional
    @Audited(action = "MONEY_DASHBOARD_EXPORTED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()",
            details = "{month: #result.dashboard().month(), branchId: #branchId}")
    public MoneyExport prepareExport(YearMonth month, Long branchId) {
        Dashboard dashboard = dashboard(month, branchId);
        Gym gym = gym();
        Branch branch = branchId == null ? null : branchService.scopedBranch(branchId);
        String scope = branch != null ? branch.getBranchCode() : gym.getGymCode() != null ? gym.getGymCode() : "gym-" + gym.getId();
        String fileName = ("syno-" + scope + "-money-" + dashboard.month() + ".xlsx").toLowerCase(Locale.ROOT);
        YearMonth m = YearMonth.parse(dashboard.month());
        Map<Long, String> names = branchRepository.findAll().stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
        List<ExpenseLine> expenses = expenseRepository.findBetween(m.atDay(1), m.atEndOfMonth(), branchId).stream()
                .map(e -> new ExpenseLine(e.getExpenseDate(), e.getBranchId() == null ? null : names.get(e.getBranchId()), e.getCategory(),
                        e.getAmount(), e.getNote()))
                .toList();
        return new MoneyExport(gym.getId(), gym.getName(), branch == null ? null : branch.getName(), fileName, dashboard, expenses);
    }

    // ── helpers ────────────────────────────────────────────────────────────────────

    private List<Sale> sales(LocalDate from, LocalDate to, ZoneId zone, Long branchId) {
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        List<Sale> sales = new ArrayList<>();
        for (Object[] row : moneyQueries.membershipSales(start, end, branchId)) {
            sales.add(new Sale(LocalDate.ofInstant((Instant) row[0], zone), amount((BigDecimal) row[1]), (Long) row[2], (Long) row[3], false));
        }
        for (MemberPtPackage p : ptRepository.findSold(start, end, branchId)) {
            sales.add(new Sale(LocalDate.ofInstant(p.getCreatedAt(), zone), amount(p.getAmount()), p.getBranchId(), null, true));
        }
        return sales;
    }

    private List<BranchTotal> branches(List<Sale> sales, List<Expense> spent, Long branchId) {
        List<Branch> branches = branchId != null ? branchRepository.findAllById(List.of(branchId)) : branchRepository.findAll(Sort.by("id"));
        Map<Long, List<Sale>> byBranch = sales.stream().collect(Collectors.groupingBy(Sale::branchId));
        Map<Long, List<Expense>> spentByBranch = spent.stream().filter(e -> e.getBranchId() != null)
                .collect(Collectors.groupingBy(Expense::getBranchId));
        return branches.stream().map(b -> {
            List<Sale> list = byBranch.getOrDefault(b.getId(), List.of());
            BigDecimal expenses = spent(spentByBranch.getOrDefault(b.getId(), List.of()));
            return new BranchTotal(b.getId(), b.getName(), list.size(), sum(list, false), sum(list, true), sum(list, null),
                    expenses, sum(list, null).subtract(expenses));
        }).sorted(Comparator.comparing(BranchTotal::total).reversed().thenComparing(BranchTotal::branchName)).toList();
    }

    private List<PlanSales> planSales(List<Sale> sales, Map<Long, MembershipPlan> plans) {
        Map<Long, List<Sale>> byPlan = sales.stream().filter(s -> !s.pt()).collect(Collectors.groupingBy(Sale::planId));
        loadPlans(byPlan.keySet(), plans);
        return byPlan.entrySet().stream().map(e -> new PlanSales(e.getKey(),
                        plans.containsKey(e.getKey()) ? plans.get(e.getKey()).getName() : null, e.getValue().size(), sum(e.getValue(), null)))
                .sorted(Comparator.comparingLong(PlanSales::sold).reversed().thenComparing(PlanSales::amount, Comparator.reverseOrder()))
                .limit(TOP_PLANS).toList();
    }

    /** Renewals due today to 29 days ahead (the renewals-due rules), grouped by plan at its current price. */
    private List<DuePlan> duePlans(LocalDate today, Long branchId, Map<Long, MembershipPlan> plans) {
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (int page = 0; ; page++) {
            Page<MemberMembership> due = membershipRepository.findRenewalsDue(today, today.plusDays(DUE_DAYS - 1L), branchId,
                    PageRequest.of(page, PAGE, Sort.by("id")));
            due.forEach(mm -> counts.merge(mm.getPlanId(), 1L, Long::sum));
            if (!due.hasNext()) break;
        }
        loadPlans(counts.keySet(), plans);
        return counts.entrySet().stream().map(e -> {
            MembershipPlan plan = plans.get(e.getKey());
            BigDecimal price = plan == null ? BigDecimal.ZERO : plan.getPrice();
            return new DuePlan(e.getKey(), plan == null ? null : plan.getName(), e.getValue(), price,
                    price.multiply(BigDecimal.valueOf(e.getValue())));
        }).sorted(Comparator.comparing(DuePlan::amount).reversed()).toList();
    }

    private void loadPlans(java.util.Collection<Long> ids, Map<Long, MembershipPlan> plans) {
        List<Long> missing = ids.stream().filter(id -> id != null && !plans.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            plans.putAll(planRepository.findAllById(missing).stream().collect(Collectors.toMap(MembershipPlan::getId, Function.identity())));
        }
    }

    /** pt null: all sales; true: PT only; false: memberships only. */
    private static BigDecimal sum(List<Sale> sales, Boolean pt) {
        return sales.stream().filter(s -> pt == null || s.pt() == pt).map(Sale::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal spent(List<Expense> expenses) {
        return expenses.stream().map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal amount(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Gym gym() {
        return gymRepository.findById(TenantContext.getGymId()).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
    }
}
