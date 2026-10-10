package com.pulseport.platform;

import com.jayway.jsonpath.JsonPath;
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

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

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
