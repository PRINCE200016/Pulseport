package com.pulseport.jobs;

import com.pulseport.attendance.Attendance;
import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.money.Expense;
import com.pulseport.money.ExpenseCategory;
import com.pulseport.money.ExpenseRepository;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D84: the monthly report email on the 1st, its PDF, once per gym and month, the owner's off switch. */
class MonthlyReportIntegrationTest extends IntegrationTestSupport {

    @Autowired private MonthlyReportStep step;
    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private ExpenseRepository expenseRepository;

    @Test
    @DisplayName("1st of the month: owner gets last month's PDF once; switched-off gym gets nothing; after the 7th nothing")
    void monthlyReport() throws Exception {
        TenantFixture fx = createTenantFixture();
        Gym gymA = fx.gymA().gym();
        ZoneId zone = ZoneId.of(gymA.getTimezone());
        YearMonth month = YearMonth.now(zone).minusMonths(1);
        LocalDate first = month.plusMonths(1).atDay(1);
        for (Gym g : new Gym[] {gymA, fx.gymB().gym()}) {
            g.setApprovedAt(Instant.parse("2025-01-01T00:00:00Z"));
            gymRepository.save(g);
        }
        Instant mid = month.atDay(10).atTime(10, 0).atZone(zone).toInstant();

        User m1 = fx.gymA().branch1().members().get(0);
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(gymA.getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("800")).build());
        membershipRepository.save(MemberMembership.builder().gymId(gymA.getId()).branchId(m1.getBranchId()).memberId(m1.getId())
                .planId(plan.getId()).startDate(month.atDay(1).minusDays(20)).endDate(month.atDay(9)).status(MembershipStatus.EXPIRED)
                .amount(new BigDecimal("700")).createdAt(month.atDay(1).minusDays(20).atStartOfDay(zone).toInstant()).build());
        membershipRepository.save(MemberMembership.builder().gymId(gymA.getId()).branchId(m1.getBranchId()).memberId(m1.getId())
                .planId(plan.getId()).startDate(month.atDay(10)).endDate(month.atDay(10).plusDays(29)).status(MembershipStatus.ACTIVE)
                .amount(new BigDecimal("800")).createdAt(mid).build());
        attendanceRepository.save(Attendance.builder().gymId(gymA.getId()).branchId(m1.getBranchId()).memberId(m1.getId())
                .checkInAt(mid).checkOutAt(mid.plusSeconds(3600)).build());
        expenseRepository.save(Expense.builder().gymId(gymA.getId()).expenseDate(month.atDay(5)).category(ExpenseCategory.RENT)
                .amount(new BigDecimal("300")).build());

        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        mockMvc.perform(put("/api/v1/owner/monthly-report").header("Authorization", ownerB).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\": false}")).andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(false));
        clearInvocations(emailService);

        step.run(first.plusDays(7));
        verify(emailService, never()).sendMonthlyReport(eq(fx.gymA().owner().getEmail()), any(), any(), any(), any(), any(), any());

        step.run(first);
        ArgumentCaptor<byte[]> pdf = ArgumentCaptor.forClass(byte[].class);
        verify(emailService).sendMonthlyReport(eq(fx.gymA().owner().getEmail()), anyString(), eq(gymA.getName()), anyString(),
                eq("en"), eq("syno-gym-" + gymA.getId() + "-report-" + month + ".pdf"), pdf.capture());
        verify(emailService, never()).sendMonthlyReport(eq(fx.gymB().owner().getEmail()), any(), any(), any(), any(), any(), any());
        try (PDDocument doc = Loader.loadPDF(pdf.getValue())) {
            String text = new PDFTextStripper().getText(doc);
            assertThat(text).contains(gymA.getName(), "Monthly report", "Collected", "₹800.00", "Expenses", "₹300.00", "₹500.00",
                    "Renewed", "Visits");
        }

        step.run(first.plusDays(1));
        verify(emailService, times(1)).sendMonthlyReport(eq(fx.gymA().owner().getEmail()), any(), any(), any(), any(), any(), any());
        String ownerA = bearer(accessTokenFor(fx.gymA().owner()));
        mockMvc.perform(get("/api/v1/owner/monthly-report").header("Authorization", ownerA))
                .andExpect(jsonPath("$.data.enabled").value(true)).andExpect(jsonPath("$.data.lastSentFor").value(month.toString()));
    }
}
