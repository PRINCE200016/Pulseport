package com.pulseport.platform;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The test database is shared, so figures are asserted as differences between a snapshot taken
 * before and after seeding known data.
 */
class PlatformDashboardIntegrationTest extends IntegrationTestSupport {

    private static final String DASHBOARD = "/api/v1/platform/dashboard";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private JdbcTemplate jdbc;

    @Test
    @DisplayName("counts by status, pending requests, revenue this month and year and renewals due change by exactly the seeded amounts")
    void figuresReflectSeededData() throws Exception {
        String adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("1000.00")).build());

        String before = dashboard(adminToken);

        createGym(GymStatus.PENDING);
        createGym(GymStatus.PENDING);
        createGym(GymStatus.BLOCKED);
        createGym(GymStatus.REJECTED);   // listed by status, not counted in the total
        createGym(GymStatus.DELETED);    // listed by status, not counted in the total
        Gym active = createGym(GymStatus.ACTIVE);
        // Counted: paid now, ends within 15 days
        subscription(active, plan, TODAY.plusDays(5), "1000.00", SubscriptionStatus.ACTIVE, Instant.now());
        // Not counted in revenue: cancelled this month
        subscription(createGym(GymStatus.ACTIVE), plan, TODAY.plusDays(200), "300.00",
                SubscriptionStatus.CANCELLED, Instant.now());
        // Not counted in revenue: recorded more than a year ago
        subscription(createGym(GymStatus.ACTIVE), plan, TODAY.plusDays(200), "500.00",
                SubscriptionStatus.ACTIVE, Instant.now().minus(Duration.ofDays(400)));

        String after = dashboard(adminToken);

        assertThat(delta(before, after, "$.data.gymsByStatus.PENDING")).isEqualTo(2);
        assertThat(delta(before, after, "$.data.gymsByStatus.BLOCKED")).isEqualTo(1);
        assertThat(delta(before, after, "$.data.gymsByStatus.ACTIVE")).isEqualTo(3);
        assertThat(delta(before, after, "$.data.gymsByStatus.REJECTED")).isEqualTo(1);
        assertThat(delta(before, after, "$.data.gymsByStatus.DELETED")).isEqualTo(1);
        assertThat(delta(before, after, "$.data.totalGyms")).isEqualTo(6);
        assertThat(delta(before, after, "$.data.pendingRequests")).isEqualTo(2);
        assertThat(delta(before, after, "$.data.revenue.thisMonth")).isEqualTo(1000);
        assertThat(delta(before, after, "$.data.revenue.thisYear")).isEqualTo(1000);
        assertThat(delta(before, after, "$.data.renewalsDueIn15Days")).isEqualTo(1);
        assertThat((String) JsonPath.read(after, "$.data.revenue.currency")).isEqualTo("INR");
        assertThat((String) JsonPath.read(after, "$.data.asOf")).isEqualTo(TODAY.toString());
    }

    @Test
    @DisplayName("active members across gyms, 12 months of revenue with zero months, and AI usage today and over 30 days")
    void membersRevenueSeriesAndAiUsage() throws Exception {
        String adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("1000.00")).build());
        String before = dashboard(adminToken);

        Gym active = createGym(GymStatus.ACTIVE);
        Gym rejected = createGym(GymStatus.REJECTED);
        Long branch = createBranch(active).getId();
        Long rejectedBranch = createBranch(rejected).getId();
        createUser(Role.MEMBER, active.getId(), branch, "ACTIVE", null);
        createUser(Role.MEMBER, active.getId(), branch, "ACTIVE", null);
        createUser(Role.MEMBER, active.getId(), branch, "PENDING", null);    // not active
        createUser(Role.MEMBER, rejected.getId(), rejectedBranch, "ACTIVE", null);   // gym never a customer
        createUser(Role.BRANCH_ADMIN, active.getId(), branch, "ACTIVE", null); // not a member
        // This month and two months ago (mid-month, so the India-time month is unambiguous)
        subscription(active, plan, TODAY.plusDays(20), "700.00", SubscriptionStatus.ACTIVE, Instant.now());
        Instant twoMonthsAgo = TODAY.withDayOfMonth(15).minusMonths(2).atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant();
        subscription(active, plan, TODAY.plusDays(20), "250.00", SubscriptionStatus.EXPIRED, twoMonthsAgo);
        User chatty = createUser(Role.MEMBER, active.getId(), branch, "ACTIVE", null);
        jdbc.update("INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count, tokens_used) VALUES (?, ?, ?, ?, ?)",
                active.getId(), chatty.getId(), TODAY, 3, 90);
        jdbc.update("INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count, tokens_used) VALUES (?, ?, ?, ?, ?)",
                active.getId(), chatty.getId(), TODAY.minusDays(10), 2, 60);

        String after = dashboard(adminToken);

        assertThat(delta(before, after, "$.data.activeMembers")).isEqualTo(3);
        List<String> months = JsonPath.read(after, "$.data.revenueByMonth[*].month");
        assertThat(months).hasSize(12);
        assertThat(months.get(11)).isEqualTo(YearMonth.from(TODAY).toString());
        assertThat(months.get(0)).isEqualTo(YearMonth.from(TODAY).minusMonths(11).toString());
        assertThat(delta(before, after, "$.data.revenueByMonth[11].amount")).isEqualTo(700);
        assertThat(delta(before, after, "$.data.revenueByMonth[9].amount")).isEqualTo(250);
        assertThat(delta(before, after, "$.data.revenueByMonth[10].amount")).isZero();
        assertThat(delta(before, after, "$.data.aiUsage.today")).isEqualTo(3);
        assertThat(delta(before, after, "$.data.aiUsage.last30Days")).isEqualTo(5);
        assertThat(delta(before, after, "$.data.aiUsage.membersLast30Days")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(after, "$.data.aiUsage.globalDailyCap")).isPositive();
    }

    @Test
    @DisplayName("every gym status is present, even with zero gyms; owner gets 403")
    void shapeAndRoles() throws Exception {
        String adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        String body = dashboard(adminToken);
        for (GymStatus status : GymStatus.values()) {
            assertThat((Object) JsonPath.read(body, "$.data.gymsByStatus." + status.name())).isNotNull();
        }

        Gym gym = createGym(GymStatus.ACTIVE);
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));
        mockMvc.perform(get(DASHBOARD).header("Authorization", ownerToken)).andExpect(status().isForbidden());
    }

    private String dashboard(String token) throws Exception {
        return mockMvc.perform(get(DASHBOARD).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static double delta(String before, String after, String path) {
        return ((Number) JsonPath.read(after, path)).doubleValue() - ((Number) JsonPath.read(before, path)).doubleValue();
    }

    private void subscription(Gym gym, SubscriptionPlan plan, LocalDate end, String amount,
                              SubscriptionStatus status, Instant createdAt) {
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(end.minusMonths(1).plusDays(1)).endDate(end).graceEndDate(end.plusDays(7))
                .status(status).amountPaid(new BigDecimal(amount)).createdAt(createdAt).build());
    }
}
