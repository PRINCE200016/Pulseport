package com.pulseport.money.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Owner money dashboard (M7.10, D54). Amounts are what staff recorded, by the day they were recorded. */
public final class MoneyDtos {

    private MoneyDtos() {}

    @Schema(name = "MoneyDay")
    public record Day(LocalDate date, BigDecimal memberships, BigDecimal pt, BigDecimal total) {}

    @Schema(name = "MoneyMonth")
    public record Month(String month, BigDecimal memberships, BigDecimal pt, BigDecimal total) {}

    @Schema(name = "MoneyBranch")
    public record BranchTotal(Long branchId, String branchName, long sales, BigDecimal memberships, BigDecimal pt, BigDecimal total) {}

    @Schema(name = "MoneyPlan")
    public record PlanSales(Long planId, String planName, long sold, BigDecimal amount) {}

    /** Renewals due in the next 30 days grouped by plan, at the plan's current price. */
    @Schema(name = "MoneyDuePlan")
    public record DuePlan(Long planId, String planName, long members, BigDecimal price, BigDecimal amount) {}

    /**
     * previousToDate is last month up to the same day (the fair comparison while the month is
     * running); changePercent compares total with it (with the full last month for a past month) and
     * is null when last month had nothing. averagePerMember = total / active members today.
     */
    @Schema(name = "MoneyDashboardDto")
    public record Dashboard(String month, LocalDate asOf, BigDecimal total, BigDecimal memberships, BigDecimal pt, long sales,
                            BigDecimal previousTotal, BigDecimal previousToDate, BigDecimal changePercent, long activeMembers,
                            BigDecimal averagePerMember, List<Day> days, List<Month> trend, List<BranchTotal> branches,
                            List<PlanSales> plans, long duesMembers, BigDecimal duesAmount, List<DuePlan> duePlans) {}
}
