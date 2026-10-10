package com.pulseport.gym;

import com.pulseport.auth.User;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OwnerSubscriptionIntegrationTest extends IntegrationTestSupport {

    private static final String MY_SUBSCRIPTION = "/api/v1/owner/subscription";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final String INTERNAL_NOTE = "Internal: paid late, waived fee";

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;

    private SubscriptionPlan plan;

    @BeforeEach
    void plan() {
        plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Pro"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("2499.00"))
                .maxBranches(3).maxMembers(200).aiBuddyEnabled(true).build());
    }

    @Test
    @DisplayName("owner sees plan, current and upcoming period, paid-until and usage of their own gym")
    void ownerView() throws Exception {
        TenantFixture fx = createTenantFixture(); // gym A: 2 active branches, 6 active members
        Gym gym = fx.gymA().gym();
        createUser(Role.MEMBER, gym.getId(), fx.gymA().branch1().branch().getId(), "PENDING", null);
        subscription(gym, TODAY.minusDays(10), TODAY.plusDays(19));
        subscription(gym, TODAY.plusDays(20), TODAY.plusDays(49));

        mockMvc.perform(get(MY_SUBSCRIPTION).header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.gymName").value(gym.getName()))
                .andExpect(jsonPath("$.data.gymStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.data.plan.name").value(plan.getName()))
                .andExpect(jsonPath("$.data.plan.aiBuddyEnabled").value(true))
                .andExpect(jsonPath("$.data.current.endDate").value(TODAY.plusDays(19).toString()))
                .andExpect(jsonPath("$.data.current.daysLeft").value(19))
                .andExpect(jsonPath("$.data.upcoming.startDate").value(TODAY.plusDays(20).toString()))
                .andExpect(jsonPath("$.data.paidUntil").value(TODAY.plusDays(49).toString()))
                .andExpect(jsonPath("$.data.usage.branchesUsed").value(2))
                .andExpect(jsonPath("$.data.usage.branchesMax").value(3))
                .andExpect(jsonPath("$.data.usage.membersUsed").value(6))
                .andExpect(jsonPath("$.data.usage.membersMax").value(200))
                .andExpect(jsonPath("$.data.current.amountPaid").value(2499.00))
                .andExpect(jsonPath("$.data.current.paidOn").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.subscriptions.length()").value(2))
                .andExpect(jsonPath("$.data.subscriptions[0].startDate").value(TODAY.plusDays(20).toString()))
                .andExpect(jsonPath("$.data.subscriptions[0].amountPaid").value(2499.00))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("paymentNote"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(INTERNAL_NOTE))));
    }

    @Test
    @DisplayName("each owner only ever sees their own gym")
    void ownGymOnly() throws Exception {
        TenantFixture fx = createTenantFixture();
        subscription(fx.gymB().gym(), TODAY.minusDays(1), TODAY.plusDays(28));

        mockMvc.perform(get(MY_SUBSCRIPTION).header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(jsonPath("$.data.gymName").value(fx.gymA().gym().getName()))
                .andExpect(jsonPath("$.data.current").doesNotExist());
        mockMvc.perform(get(MY_SUBSCRIPTION).header("Authorization", bearer(accessTokenFor(fx.gymB().owner()))))
                .andExpect(jsonPath("$.data.gymName").value(fx.gymB().gym().getName()))
                .andExpect(jsonPath("$.data.current.endDate").value(TODAY.plusDays(28).toString()));
    }

    @Test
    @DisplayName("in grace: the ended period is current with negative daysLeft, and the GRACE header is set")
    void grace() throws Exception {
        Gym gym = createGym(GymStatus.GRACE);
        User owner = createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null);
        subscription(gym, TODAY.minusDays(33), TODAY.minusDays(3));

        mockMvc.perform(get(MY_SUBSCRIPTION).header("Authorization", bearer(accessTokenFor(owner))))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Gym-Status", "GRACE"))
                .andExpect(jsonPath("$.data.gymStatus").value("GRACE"))
                .andExpect(jsonPath("$.data.current.daysLeft").value(-3))
                .andExpect(jsonPath("$.data.current.graceEndDate").value(TODAY.plusDays(4).toString()));
    }

    @Test
    @DisplayName("only Gym Owners: branch admin, member and platform admin get 403; anonymous 401")
    void roles() throws Exception {
        TenantFixture fx = createTenantFixture();
        List<User> others = List.of(fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0),
                createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null));
        for (User user : others) {
            mockMvc.perform(get(MY_SUBSCRIPTION).header("Authorization", bearer(accessTokenFor(user))))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get(MY_SUBSCRIPTION)).andExpect(status().isUnauthorized());
    }

    private void subscription(Gym gym, LocalDate start, LocalDate end) {
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(start).endDate(end).graceEndDate(end.plusDays(7)).status(SubscriptionStatus.ACTIVE)
                .amountPaid(new BigDecimal("2499.00")).paymentNote(INTERNAL_NOTE).build());
    }
}
