package com.pulseport.member;

import com.pulseport.auth.User;
import com.pulseport.branding.GymPage;
import com.pulseport.branding.GymPageRepository;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 1 #10 (D71): the Home renewal nudge: same plan at today's price, and how to reach the gym. */
class HomeRenewalIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private GymPageRepository gymPageRepository;

    private TenantFixture fx;
    private User member;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        member = fx.gymA().branch1().members().get(0);
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
    }

    private MembershipPlan plan(String price) {
        return planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Quarterly")).durationDays(90).price(new BigDecimal(price)).build());
    }

    private void membership(MembershipPlan plan, LocalDate end) {
        membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(end.minusDays(89)).endDate(end)
                .amount(new BigDecimal("3000")).status(MembershipStatus.ACTIVE).build());
    }

    private ResultActions home() throws Exception {
        return mockMvc.perform(get("/api/v1/me/home").header("Authorization", bearer(accessTokenFor(member)))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("ending in 3 days: alert, the same plan at its current price, branch phone and WhatsApp")
    void expiringSoon() throws Exception {
        MembershipPlan plan = plan("3000");
        membership(plan, today.plusDays(3));
        plan.setPrice(new BigDecimal("3300"));
        planRepository.save(plan);
        Branch branch = fx.gymA().branch1().branch();
        branch.setPhone("9811122233");
        branchRepository.save(branch);
        gymPageRepository.save(GymPage.builder().gymId(member.getGymId()).whatsapp("9811122244").updatedAt(java.time.Instant.now()).build());

        home().andExpect(jsonPath("$.data.membership.daysLeft").value(3))
                .andExpect(jsonPath("$.data.membership.alert").value(true))
                .andExpect(jsonPath("$.data.membership.renewPlanName").value(plan.getName()))
                .andExpect(jsonPath("$.data.membership.renewPrice").value(3300))
                .andExpect(jsonPath("$.data.contact.phone").value("9811122233"))
                .andExpect(jsonPath("$.data.contact.whatsapp").value("9811122244"));
    }

    @Test
    @DisplayName("a plan no longer offered gives no renew plan; without a branch phone the gym phone is used")
    void planWithdrawn() throws Exception {
        MembershipPlan plan = plan("3000");
        membership(plan, today.minusDays(2));
        plan.setActive(false);
        planRepository.save(plan);
        Branch branch = fx.gymA().branch1().branch();
        branch.setPhone(null);
        branchRepository.save(branch);
        Gym gym = fx.gymA().gym();

        home().andExpect(jsonPath("$.data.membership.alert").value(true))
                .andExpect(jsonPath("$.data.membership.renewPlanName").value(nullValue()))
                .andExpect(jsonPath("$.data.membership.renewPrice").value(nullValue()))
                .andExpect(jsonPath("$.data.contact.phone").value(gym.getPhone()))
                .andExpect(jsonPath("$.data.contact.whatsapp").value(nullValue()));
    }
}
