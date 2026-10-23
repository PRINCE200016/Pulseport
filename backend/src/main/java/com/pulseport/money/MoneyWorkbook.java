package com.pulseport.money;

import com.pulseport.money.dto.MoneyDtos.BranchTotal;
import com.pulseport.money.dto.MoneyDtos.Dashboard;
import com.pulseport.money.dto.MoneyDtos.Day;
import com.pulseport.money.dto.MoneyDtos.DuePlan;
import com.pulseport.money.dto.MoneyDtos.Month;
import com.pulseport.money.dto.MoneyDtos.PlanSales;
import com.pulseport.report.SpreadsheetText;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The money dashboard as an XLSX file (M7.10, FastExcel like the reports, D31): Summary, Daily,
 * Months, Branches, Plans and Renewals due sheets, each with a bold frozen header row.
 */
final class MoneyWorkbook {

    private static final String MONEY = "\"₹\"#,##0.00";

    private MoneyWorkbook() {}

    static void write(MoneyService.MoneyExport export, OutputStream out) throws IOException {
        Dashboard d = export.dashboard();
        Workbook wb = new Workbook(out, "PulsePort", "1.0");

        Worksheet summary = wb.newWorksheet("Summary");
        summary.value(0, 0, SpreadsheetText.safe(export.gymName()));
        summary.style(0, 0).bold().set();
        summary.value(1, 0, "Money dashboard " + d.month() + " (as of " + d.asOf() + ")");
        summary.value(2, 0, "Branch: " + (export.branchName() != null ? SpreadsheetText.safe(export.branchName()) : "All branches"));
        Object[][] lines = {
                {"Collected", d.total()}, {"Memberships", d.memberships()}, {"Personal training", d.pt()}, {"Sales", d.sales()},
                {"Last month", d.previousTotal()}, {"Last month to the same day", d.previousToDate()},
                {"Change (%)", d.changePercent()}, {"Active members", d.activeMembers()}, {"Average per active member", d.averagePerMember()},
                {"Renewals due in 30 days (members)", d.duesMembers()}, {"Renewals due in 30 days (at plan prices)", d.duesAmount()}};
        for (int i = 0; i < lines.length; i++) {
            int r = i + 4;
            summary.value(r, 0, (String) lines[i][0]);
            Object v = lines[i][1];
            if (v instanceof BigDecimal b) {
                summary.value(r, 1, b);
                if (!"Change (%)".equals(lines[i][0])) summary.style(r, 1).format(MONEY).set();
            } else if (v instanceof Number n) {
                summary.value(r, 1, n);
            }
        }
        summary.value(lines.length + 5, 0, "Amounts are as recorded on memberships and PT packages, by the day they were recorded; cancelled ones are left out.");
        summary.width(0, 42);
        summary.width(1, 16);
        summary.finish();

        Worksheet daily = sheet(wb, "Daily", "Date", "Memberships", "Personal training", "Total");
        int r = 1;
        for (Day day : d.days()) {
            date(daily, r, 0, day.date());
            money(daily, r, 1, day.memberships());
            money(daily, r, 2, day.pt());
            money(daily, r++, 3, day.total());
        }
        daily.finish();

        Worksheet months = sheet(wb, "Months", "Month", "Memberships", "Personal training", "Total");
        r = 1;
        for (Month m : d.trend()) {
            months.value(r, 0, m.month());
            money(months, r, 1, m.memberships());
            money(months, r, 2, m.pt());
            money(months, r++, 3, m.total());
        }
        months.finish();

        Worksheet branches = sheet(wb, "Branches", "Branch", "Sales", "Memberships", "Personal training", "Total");
        r = 1;
        for (BranchTotal b : d.branches()) {
            branches.value(r, 0, SpreadsheetText.safe(b.branchName()));
            branches.value(r, 1, b.sales());
            money(branches, r, 2, b.memberships());
            money(branches, r, 3, b.pt());
            money(branches, r++, 4, b.total());
        }
        branches.finish();

        Worksheet plans = sheet(wb, "Plans", "Plan", "Sold", "Amount");
        r = 1;
        for (PlanSales p : d.plans()) {
            if (p.planName() != null) plans.value(r, 0, SpreadsheetText.safe(p.planName()));
            plans.value(r, 1, p.sold());
            money(plans, r++, 2, p.amount());
        }
        plans.finish();

        Worksheet dues = sheet(wb, "Renewals due", "Plan", "Members", "Plan price", "Expected");
        r = 1;
        for (DuePlan p : d.duePlans()) {
            if (p.planName() != null) dues.value(r, 0, SpreadsheetText.safe(p.planName()));
            dues.value(r, 1, p.members());
            money(dues, r, 2, p.price());
            money(dues, r++, 3, p.amount());
        }
        dues.finish();
        wb.finish();
    }

    private static Worksheet sheet(Workbook wb, String name, String... headers) {
        Worksheet ws = wb.newWorksheet(name);
        for (int c = 0; c < headers.length; c++) {
            ws.value(0, c, headers[c]);
            ws.style(0, c).bold().set();
            ws.width(c, c == 0 ? 22 : 16);
        }
        ws.freezePane(0, 1);
        return ws;
    }

    private static void money(Worksheet ws, int r, int c, BigDecimal value) {
        ws.value(r, c, value);
        ws.style(r, c).format(MONEY).set();
    }

    private static void date(Worksheet ws, int r, int c, LocalDate value) {
        ws.value(r, c, value);
        ws.style(r, c).format("yyyy-mm-dd").set();
    }
}
