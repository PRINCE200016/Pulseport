package com.pulseport.platform;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RenewalsDueIntegrationTest extends IntegrationTestSupport {

    private static final String RENEWALS = "/api/v1/platform/renewals-due";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;

    private String adminToken;
    private SubscriptionPlan plan;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).build());
    }

    @Test
    @DisplayName("lists gyms whose latest coverage ends within the window, soonest first, with daysLeft")
    void window() throws Exception {
        Gym in5 = gym(GymStatus.ACTIVE, TODAY.plusDays(5));
        Gym in20 = gym(GymStatus.ACTIVE, TODAY.plusDays(20));
        Gym inGrace = gym(GymStatus.GRACE, TODAY.minusDays(2));
        Gym onHold = gym(GymStatus.ON_HOLD, TODAY.plusDays(1));
        Gym blocked = gym(GymStatus.BLOCKED, TODAY.minusDays(30));
        Gym renewed = gym(GymStatus.ACTIVE, TODAY.plusDays(3));
        subscription(renewed, TODAY.plusDays(4), TODAY.plusDays(40)); // already renewed

        Map<Long, Integer> within15 = due(15);
        assertThat(within15).containsEntry(in5.getId(), 5)
                .containsEntry(inGrace.getId(), -2)
                .containsEntry(onHold.getId(), 1)
                .doesNotContainKeys(in20.getId(), blocked.getId(), renewed.getId());

        assertThat(due(30)).containsKey(in20.getId());

        List<Long> order = List.copyOf(within15.keySet());
        assertThat(order.indexOf(inGrace.getId())).isLessThan(order.indexOf(onHold.getId()));
        assertThat(order.indexOf(onHold.getId())).isLessThan(order.indexOf(in5.getId()));
    }

    @Test
    @DisplayName("each row carries gym, owner contact and plan details")
    void rowContents() throws Exception {
        Gym gym = gym(GymStatus.ACTIVE, TODAY.plusDays(2));
        String body = mockMvc.perform(get(RENEWALS).param("days", "3").param("size", "100").header("Authorization", adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> rows = JsonPath.read(body, "$.data.items[?(@.gymId == %d)]".formatted(gym.getId()));
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)).containsEntry("gymName", gym.getName())
                .containsEntry("planName", plan.getName())
                .containsEntry("gymStatus", "ACTIVE")
                .containsEntry("endDate", TODAY.plusDays(2).toString())
                .containsKeys("ownerName", "email", "phone", "graceEndDate");
    }

    @Test
    @DisplayName("days defaults to 15 and must be 1..90; Platform Admin only")
    void parametersAndRoles() throws Exception {
        mockMvc.perform(get(RENEWALS).header("Authorization", adminToken)).andExpect(status().isOk());
        for (String bad : new String[]{"0", "91"}) {
            mockMvc.perform(get(RENEWALS).param("days", bad).header("Authorization", adminToken))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("days"));
        }
        mockMvc.perform(get(RENEWALS).param("days", "abc").header("Authorization", adminToken))
                .andExpect(status().isBadRequest());

        Gym gym = createGym(GymStatus.ACTIVE);
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));
        mockMvc.perform(get(RENEWALS).header("Authorization", ownerToken)).andExpect(status().isForbidden());
    }

    /** gymId -> daysLeft, in response order. */
    private Map<Long, Integer> due(int days) throws Exception {
        String body = mockMvc.perform(get(RENEWALS).param("days", String.valueOf(days)).param("size", "100")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$.data.items[*].gymId");
        List<Number> left = JsonPath.read(body, "$.data.items[*].daysLeft");
        Map<Long, Integer> result = new java.util.LinkedHashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            result.put(ids.get(i).longValue(), left.get(i).intValue());
        }
        return result;
    }

    private Gym gym(GymStatus status, LocalDate endDate) {
        Gym gym = createGym(status);
        subscription(gym, endDate.minusMonths(1).plusDays(1), endDate);
        return gym;
    }

    private void subscription(Gym gym, LocalDate start, LocalDate end) {
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(start).endDate(end).graceEndDate(end.plusDays(7)).status(SubscriptionStatus.ACTIVE).build());
    }
}
