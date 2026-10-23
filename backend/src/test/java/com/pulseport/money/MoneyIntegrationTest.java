package com.pulseport.money;

import com.pulseport.auth.User;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import com.pulseport.training.MemberPtPackage;
import com.pulseport.training.MemberPtPackageRepository;
import com.pulseport.training.PtPackage;
import com.pulseport.training.PtPackageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.10 money dashboard: totals, days, branches, plans, last month, dues, export, scope and feature. */
class MoneyIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private PtPackageRepository ptPackageRepository;
    @Autowired private MemberPtPackageRepository memberPtRepository;

    private TenantFixture fx;
    private String owner;
    private ZoneId zone;
    private LocalDate today;
    private MembershipPlan monthly;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.MONEY_DASHBOARD);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        zone = ZoneId.of(fx.gymA().gym().getTimezone());
        today = LocalDate.now(zone);
        monthly = planRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1200.00")).build());
    }

    private void sell(User member, String amount, Instant recordedAt, LocalDate end, MembershipStatus status) {
        membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .planId(monthly.getId()).startDate(end.minusDays(29)).endDate(end).status(status).amount(new BigDecimal(amount))
                .createdAt(recordedAt).build());
    }

    @Test
    @DisplayName("collected this month by day, branch and plan with PT; last month compared; renewals due at plan prices; export")
    void dashboard() throws Exception {
        User m1 = fx.gymA().branch1().members().get(0);
        User m2 = fx.gymA().branch2().members().get(0);
        User m3 = fx.gymA().branch1().members().get(1);
        Instant now = Instant.now();
        sell(m1, "1000", now, today.plusDays(10), MembershipStatus.ACTIVE);
        sell(m3, "999", now, today.plusDays(40), MembershipStatus.CANCELLED);
        sell(m2, "400", today.minusMonths(1).withDayOfMonth(1).atTime(12, 0).atZone(zone).toInstant(), today.minusDays(3),
                MembershipStatus.EXPIRED);
        PtPackage pkg = ptPackageRepository.save(PtPackage.builder().gymId(m2.getGymId()).name("PT").sessions(5).validityDays(30)
                .price(new BigDecimal("500")).build());
        memberPtRepository.save(MemberPtPackage.builder().gymId(m2.getGymId()).branchId(m2.getBranchId()).memberId(m2.getId())
                .packageId(pkg.getId()).packageName("PT").sessionsTotal(5).startDate(today).endDate(today.plusDays(29))
                .amount(new BigDecimal("500")).createdAt(now).build());

        mockMvc.perform(get("/api/v1/owner/money").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.month").value(YearMonth.from(today).toString()))
                .andExpect(jsonPath("$.data.total").value(1500.0))
                .andExpect(jsonPath("$.data.memberships").value(1000.0))
                .andExpect(jsonPath("$.data.pt").value(500.0))
                .andExpect(jsonPath("$.data.sales").value(2))
                .andExpect(jsonPath("$.data.previousTotal").value(400.0))
                .andExpect(jsonPath("$.data.changePercent").value(275.0))
                .andExpect(jsonPath("$.data.days", hasSize(today.getDayOfMonth())))
                .andExpect(jsonPath("$.data.days[%d].total".formatted(today.getDayOfMonth() - 1)).value(1500.0))
                .andExpect(jsonPath("$.data.trend", hasSize(6)))
                .andExpect(jsonPath("$.data.trend[5].total").value(1500.0))
                .andExpect(jsonPath("$.data.trend[4].total").value(400.0))
                .andExpect(jsonPath("$.data.branches", hasSize(2)))
                .andExpect(jsonPath("$.data.branches[0].total").value(1000.0))
                .andExpect(jsonPath("$.data.plans", hasSize(1)))
                .andExpect(jsonPath("$.data.plans[0].sold").value(1))
                .andExpect(jsonPath("$.data.duesMembers").value(1))
                .andExpect(jsonPath("$.data.duesAmount").value(1200.0));

        mockMvc.perform(get("/api/v1/owner/money").param("branchId", String.valueOf(m2.getBranchId())).header("Authorization", owner))
                .andExpect(jsonPath("$.data.total").value(500.0))
                .andExpect(jsonPath("$.data.branches", hasSize(1)))
                .andExpect(jsonPath("$.data.duesMembers").value(0));

        mockMvc.perform(get("/api/v1/owner/money/export").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", startsWith("attachment; filename=\"pulseport-")));
    }

    @Test
    @DisplayName("owner only; another gym's branch is 404 and its sales never show; feature off is 403")
    void scopeAndFeature() throws Exception {
        sell(fx.gymB().branch1().members().get(0), "700", Instant.now(), today.plusDays(5), MembershipStatus.ACTIVE);
        mockMvc.perform(get("/api/v1/owner/money").header("Authorization", owner)).andExpect(jsonPath("$.data.total").value(0.0));
        mockMvc.perform(get("/api/v1/owner/money").param("branchId", String.valueOf(fx.gymB().branch1().branch().getId()))
                .header("Authorization", owner)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/owner/money").header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin()))))
                .andExpect(status().isForbidden());

        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE);
        mockMvc.perform(get("/api/v1/owner/money").header("Authorization", owner))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }
}
