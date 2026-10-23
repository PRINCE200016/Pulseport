package com.pulseport.referral;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.8 referrals: code and link, join with ?ref, reward on approval, earned rewards on renewal, settings, scope and feature. */
class ReferralIntegrationTest extends IntegrationTestSupport {

    @Autowired private GymRepository gymRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private MemberReferralRepository referralRepository;

    private TenantFixture fx;
    private String owner;
    private LocalDate today;
    private Branch branch1;
    private MembershipPlan plan;
    private User referrer;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        gym.setGymCode("R" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        subscribeGym(gym, PlanFeature.REFERRALS);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        today = LocalDate.now(ZoneId.of(gym.getTimezone()));
        branch1 = fx.gymA().branch1().branch();
        plan = planRepository.save(MembershipPlan.builder().gymId(gym.getId()).branchId(branch1.getId()).accessType(AccessType.SINGLE_BRANCH)
                .name(unique("Monthly")).durationDays(30).price(BigDecimal.TEN).build());
        referrer = fx.gymA().branch1().members().get(0);
    }

    private MemberMembership cover(User member, LocalDate start, LocalDate end) {
        return membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .planId(plan.getId()).startDate(start).endDate(end).status(MembershipStatus.ACTIVE).build());
    }

    private ResultActions setReward(String token, int days) throws Exception {
        return mockMvc.perform(put("/api/v1/owner/referral-settings").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"rewardDays\": %d}".formatted(days)));
    }

    private String code(User member) throws Exception {
        String body = mockMvc.perform(get("/api/v1/me/referrals").header("Authorization", bearer(accessTokenFor(member))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.code");
    }

    private Long join(Branch branch, String ref) throws Exception {
        String body = mockMvc.perform(post("/api/v1/public/join/{t}", branch.getMemberQrToken())
                        .header("X-Forwarded-For", "198.18.%d.%d".formatted(UUID.randomUUID().hashCode() & 0xFF, UUID.randomUUID().hashCode() & 0xFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "Rahul Kumar Sharma", "email": "%s@example.com", "phone": "9876543210", "password": "Secret#123",
                                 "healthDataConsent": true, "ref": "%s"}
                                """.formatted(unique("friend"), ref)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.memberId")).longValue();
    }

    private void approve(Long memberId) throws Exception {
        mockMvc.perform(patch("/api/v1/manage/approvals/{id}/approve", memberId).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\": %d}".formatted(plan.getId())))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("an approved friend adds the reward to the referrer's current membership and moves the next one; both apps show it")
    void rewardOnApproval() throws Exception {
        MemberMembership current = cover(referrer, today.minusDays(10), today.plusDays(19));
        MemberMembership next = cover(referrer, today.plusDays(20), today.plusDays(49));
        setReward(owner, 10).andExpect(status().isOk()).andExpect(jsonPath("$.data.rewardDays").value(10));

        String code = code(referrer);
        assertThat(code).matches("[A-Z2-9]{8}");
        assertThat(code(referrer)).isEqualTo(code);
        mockMvc.perform(get("/api/v1/me/referrals").header("Authorization", bearer(accessTokenFor(referrer))))
                .andExpect(jsonPath("$.data.link", endsWith("/join/" + branch1.getMemberQrToken() + "?ref=" + code)))
                .andExpect(jsonPath("$.data.rewardDays").value(10));

        Long friend = join(branch1, code.toLowerCase());
        mockMvc.perform(get("/api/v1/me/referrals").header("Authorization", bearer(accessTokenFor(referrer))))
                .andExpect(jsonPath("$.data.referrals[0].status").value("PENDING"))
                .andExpect(jsonPath("$.data.referrals[0].friendName").value("Rahul S."));
        approve(friend);

        assertThat(membershipRepository.findById(current.getId()).orElseThrow().getEndDate()).isEqualTo(today.plusDays(29));
        MemberMembership moved = membershipRepository.findById(next.getId()).orElseThrow();
        assertThat(moved.getStartDate()).isEqualTo(today.plusDays(30));
        assertThat(moved.getEndDate()).isEqualTo(today.plusDays(59));

        String referrerToken = bearer(accessTokenFor(referrer));
        mockMvc.perform(get("/api/v1/me/referrals").header("Authorization", referrerToken))
                .andExpect(jsonPath("$.data.referrals[0].status").value("REWARDED"))
                .andExpect(jsonPath("$.data.daysEarned").value(10));
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", referrerToken))
                .andExpect(jsonPath("$.data.items[*].type", hasItem("REFERRAL_REWARD")));
        mockMvc.perform(get("/api/v1/manage/referrals/summary").header("Authorization", owner))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.joined").value(1))
                .andExpect(jsonPath("$.data.daysGiven").value(10));
        mockMvc.perform(get("/api/v1/manage/referrals").header("Authorization", owner))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].referrerName").value(referrer.getFullName()))
                .andExpect(jsonPath("$.data.items[0].referredName").value("Rahul Kumar Sharma"))
                .andExpect(jsonPath("$.data.items[0].referredStatus").value("ACTIVE"));
    }

    @Test
    @DisplayName("a referrer with no membership keeps the reward until the next membership; rewards off gives none")
    void earnedThenApplied() throws Exception {
        setReward(owner, 7);
        String code = code(referrer);
        approve(join(branch1, code));
        MemberReferral earned = referralRepository.findByReferrerIdOrderByCreatedAtDesc(referrer.getId()).get(0);
        assertThat(earned.getStatus()).isEqualTo(MemberReferral.Status.EARNED);

        mockMvc.perform(post("/api/v1/manage/members/{id}/memberships", referrer.getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\": %d}".formatted(plan.getId())))
                .andExpect(status().isCreated());
        MemberReferral rewarded = referralRepository.findById(earned.getId()).orElseThrow();
        assertThat(rewarded.getStatus()).isEqualTo(MemberReferral.Status.REWARDED);
        assertThat(membershipRepository.findById(rewarded.getMembershipId()).orElseThrow().getEndDate()).isEqualTo(today.plusDays(36));

        setReward(owner, 0);
        approve(join(branch1, code));
        assertThat(referralRepository.findByReferrerIdOrderByCreatedAtDesc(referrer.getId()).get(0).getStatus())
                .isEqualTo(MemberReferral.Status.NO_REWARD);
    }

    @Test
    @DisplayName("unknown codes and codes from another gym are ignored; settings are owner-only and 0-60; feature off is 403")
    void ignoredCodesSettingsAndFeature() throws Exception {
        subscribeGym(fx.gymB().gym(), PlanFeature.REFERRALS);
        String otherGymCode = code(fx.gymB().branch1().members().get(0));
        join(branch1, "NOSUCHCD");
        join(branch1, otherGymCode);
        mockMvc.perform(get("/api/v1/manage/referrals/summary").header("Authorization", owner))
                .andExpect(jsonPath("$.data.total").value(0));

        setReward(bearer(accessTokenFor(fx.gymA().branch1().admin())), 5).andExpect(status().isForbidden());
        setReward(owner, 61).andExpect(status().isBadRequest());

        // Branch admins see friends who joined their branch only
        setReward(owner, 5);
        join(fx.gymA().branch2().branch(), code(referrer));
        mockMvc.perform(get("/api/v1/manage/referrals").header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin()))))
                .andExpect(jsonPath("$.data.items", hasSize(0)));
        mockMvc.perform(get("/api/v1/manage/referrals").header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin()))))
                .andExpect(jsonPath("$.data.items", hasSize(1)));

        subscribeGym(fx.gymA().gym(), PlanFeature.CLASSES);
        mockMvc.perform(get("/api/v1/me/referrals").header("Authorization", bearer(accessTokenFor(referrer))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
        join(branch1, code(fx.gymB().branch1().members().get(0)));
        assertThat(userRepository.findById(referrer.getId()).orElseThrow().getReferralCode()).isNotNull();
    }
}
