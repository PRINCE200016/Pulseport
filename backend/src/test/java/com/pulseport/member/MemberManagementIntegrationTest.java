package com.pulseport.member;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.security.Role;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.4: member list, detail, edits, status, memberships, renewals due; scopes per D5. */
class MemberManagementIntegrationTest extends IntegrationTestSupport {

    private static final String MEMBERS = "/api/v1/manage/members";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private MembershipPlan plan30;
    private User active;   // branch 1, covered for 20 more days
    private User expiring; // branch 1, coverage ends in 3 days
    private User expired;  // branch 1, coverage ended yesterday
    private User renewed;  // branch 2, ends in 5 days but already renewed
    private String owner;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        SubscriptionPlan subscriptionPlan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(subscriptionPlan.getId())
                .startDate(TODAY.minusDays(5)).endDate(TODAY.plusDays(25)).graceEndDate(TODAY.plusDays(32))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
        plan30 = membershipPlanRepository.save(MembershipPlan.builder().gymId(gym.getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500.00")).build());

        active = fx.gymA().branch1().members().get(0);
        expiring = fx.gymA().branch1().members().get(1);
        expired = fx.gymA().branch1().members().get(2);
        renewed = fx.gymA().branch2().members().get(0);
        membership(active, TODAY.minusDays(10), TODAY.plusDays(20));
        membership(expiring, TODAY.minusDays(26), TODAY.plusDays(3));
        membership(expired, TODAY.minusDays(30), TODAY.minusDays(1));
        membership(renewed, TODAY.minusDays(24), TODAY.plusDays(5));
        membership(renewed, TODAY.plusDays(6), TODAY.plusDays(35));
        active.setUserCode("TMC" + active.getId() + "-M0001");
        userRepository.save(active);
        owner = accessTokenFor(fx.gymA().owner());
    }

    private MemberMembership membership(User member, LocalDate start, LocalDate end) {
        return memberMembershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan30.getId()).startDate(start).endDate(end)
                .status(MembershipStatus.ACTIVE).build());
    }

    private ResultActions list(String token, String... params) throws Exception {
        var request = get(MEMBERS).header("Authorization", bearer(token));
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private ResultActions assign(String token, User member, String body) throws Exception {
        return mockMvc.perform(post(MEMBERS + "/{id}/memberships", member.getId()).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    @DisplayName("list: owner sees all branches, filters by branch, coverage state and search")
    void listAndFilters() throws Exception {
        list(owner).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalItems").value(6));
        list(owner, "branchId", String.valueOf(fx.gymA().branch2().branch().getId()))
                .andExpect(jsonPath("$.data.totalItems").value(3));
        list(owner, "membershipState", "EXPIRING")
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder(expiring.getId().intValue())));
        list(owner, "membershipState", "ACTIVE")
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder(active.getId().intValue(), renewed.getId().intValue())));
        // EXPIRED includes members who never had a membership (the other fixture members)
        list(owner, "membershipState", "EXPIRED").andExpect(jsonPath("$.data.totalItems").value(3));
        list(owner, "search", active.getUserCode().toLowerCase())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].memberCode").value(active.getUserCode()))
                .andExpect(jsonPath("$.data.items[0].membershipState").value("ACTIVE"))
                .andExpect(jsonPath("$.data.items[0].daysLeft").value(20))
                .andExpect(jsonPath("$.data.items[0].currentPlanName").value(plan30.getName()));
        list(owner, "search", "%").andExpect(jsonPath("$.data.totalItems").value(0));
        list(owner, "sort", "passwordHash,asc").andExpect(status().isBadRequest());
        list(owner, "membershipState", "SOMEDAY").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("a Branch Admin sees only their branch, even when passing another branchId")
    void branchAdminScope() throws Exception {
        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        list(admin1).andExpect(jsonPath("$.data.totalItems").value(3));
        list(admin1, "branchId", String.valueOf(fx.gymA().branch2().branch().getId()))
                .andExpect(jsonPath("$.data.totalItems").value(0));
        mockMvc.perform(get(MEMBERS + "/{id}", renewed.getId()).header("Authorization", bearer(admin1)))
                .andExpect(status().isNotFound());
        assign(admin1, renewed, "{\"planId\": %d}".formatted(plan30.getId())).andExpect(status().isNotFound());
        mockMvc.perform(get(MEMBERS + "/{id}", fx.gymB().branch1().members().get(0).getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(MEMBERS + "/{id}", fx.gymA().branch1().admin().getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("detail and update of basic details; the update is audited")
    void detailAndUpdate() throws Exception {
        mockMvc.perform(get(MEMBERS + "/{id}", expiring.getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.membershipState").value("EXPIRING"))
                .andExpect(jsonPath("$.data.paidUntil").value(TODAY.plusDays(3).toString()))
                .andExpect(jsonPath("$.data.currentMembership.daysLeft").value(3))
                .andExpect(jsonPath("$.data.currentMembership.current").value(true));

        mockMvc.perform(put(MEMBERS + "/{id}", expiring.getId()).header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Priya Kulkarni\", \"phone\": \"9123456780\", \"gender\": \"FEMALE\", "
                                + "\"dateOfBirth\": \"1998-02-10\", \"emergencyContact\": \"+919812345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Priya Kulkarni"))
                .andExpect(jsonPath("$.data.profile.gender").value("FEMALE"))
                .andExpect(jsonPath("$.data.profile.emergencyContact").value("+919812345678"))
                .andExpect(jsonPath("$.data.email").value(expiring.getEmail()));
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("USER", expiring.getId()))
                .extracting(AuditLog::getAction).contains("MEMBER_UPDATED");

        mockMvc.perform(put(MEMBERS + "/{id}", expiring.getId()).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"\", \"phone\": \"12\", \"emergencyContact\": \"abc\", \"dateOfBirth\": \"2999-01-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'emergencyContact')]").exists());
    }

    @Test
    @DisplayName("deactivating locks the member out at once; reactivating works; repeats and pending members are 422")
    void statusChanges() throws Exception {
        String memberToken = accessTokenFor(active);
        mockMvc.perform(patch(MEMBERS + "/{id}/status", active.getId()).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(memberToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_INACTIVE"));
        list(owner, "status", "INACTIVE").andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder(active.getId().intValue())));
        mockMvc.perform(patch(MEMBERS + "/{id}/status", active.getId()).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"INACTIVE\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(patch(MEMBERS + "/{id}/status", active.getId()).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isOk());
        login(active.getEmail(), PASSWORD).andExpect(status().isOk());

        User pending = createUser(Role.MEMBER, fx.gymA().gym().getId(), fx.gymA().branch1().branch().getId(), "PENDING", null);
        mockMvc.perform(patch(MEMBERS + "/{id}/status", pending.getId()).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ACTIVE\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("renewal starts the day after paid-up coverage; expired members start today; overlaps are refused")
    void assignAndRenew() throws Exception {
        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        assign(admin1, expiring, "{\"planId\": %d, \"amount\": 1500}".formatted(plan30.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.startDate").value(TODAY.plusDays(4).toString()))
                .andExpect(jsonPath("$.data.endDate").value(TODAY.plusDays(33).toString()))
                .andExpect(jsonPath("$.data.current").value(false));
        // Renewed: no longer expiring, no longer due
        mockMvc.perform(get(MEMBERS + "/{id}", expiring.getId()).header("Authorization", bearer(admin1)))
                .andExpect(jsonPath("$.data.membershipState").value("ACTIVE"))
                .andExpect(jsonPath("$.data.paidUntil").value(TODAY.plusDays(33).toString()));

        assign(admin1, expired, "{\"planId\": %d}".formatted(plan30.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.startDate").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.current").value(true));

        assign(admin1, active, "{\"planId\": %d, \"startDate\": \"%s\"}".formatted(plan30.getId(), TODAY.plusDays(10)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("startDate"));
        assign(admin1, active, "{\"planId\": %d, \"startDate\": \"%s\"}".formatted(plan30.getId(), TODAY.minusDays(31)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(MEMBERS + "/{id}/memberships", expiring.getId()).header("Authorization", bearer(admin1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].startDate").value(TODAY.plusDays(4).toString()));
    }

    @Test
    @DisplayName("cancel: only active memberships, reason kept, out-of-scope is 404")
    void cancel() throws Exception {
        MemberMembership m = memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(active.getId()).get(0);
        String path = "/api/v1/manage/memberships/{id}/cancel";
        mockMvc.perform(patch(path, m.getId()).header("Authorization", bearer(accessTokenFor(fx.gymB().owner())))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"x\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch(path, m.getId()).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Paid by mistake\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelReason").value("Paid by mistake"))
                .andExpect(jsonPath("$.data.daysLeft").doesNotExist());
        mockMvc.perform(patch(path, m.getId()).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"again\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get(MEMBERS + "/{id}", active.getId()).header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.membershipState").value("EXPIRED"));
    }

    @Test
    @DisplayName("renewals due: not renewed, within the window, scoped to the branch for a Branch Admin")
    void renewalsDue() throws Exception {
        String path = "/api/v1/manage/renewals-due";
        mockMvc.perform(get(path).param("days", "7").header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].memberId", containsInAnyOrder(expiring.getId().intValue())))
                .andExpect(jsonPath("$.data.items[0].daysLeft").value(3));
        // The renewed member's first period is excluded; its renewal ends in 35 days
        mockMvc.perform(get(path).param("days", "30").header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.items[*].memberId", containsInAnyOrder(
                        expiring.getId().intValue(), active.getId().intValue())))
                .andExpect(jsonPath("$.data.items[0].memberId").value(expiring.getId()));
        mockMvc.perform(get(path).param("days", "40").header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.items", hasSize(3)))
                .andExpect(jsonPath("$.data.items[2].memberId").value(renewed.getId()));
        String admin2 = accessTokenFor(fx.gymA().branch2().admin());
        mockMvc.perform(get(path).param("days", "40").header("Authorization", bearer(admin2)))
                .andExpect(jsonPath("$.data.items[*].memberId", containsInAnyOrder(renewed.getId().intValue())));
        mockMvc.perform(get(path).param("days", "0").header("Authorization", bearer(owner))).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("D5: after a transfer the new branch sees the whole membership history; the old branch sees nothing")
    void historyFollowsTheMemberAfterTransfer() throws Exception {
        // Simulate a transfer (M5.5): the member moves to branch 2; the old membership keeps branch 1
        expiring.setBranchId(fx.gymA().branch2().branch().getId());
        userRepository.save(expiring);
        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        String admin2 = accessTokenFor(fx.gymA().branch2().admin());

        mockMvc.perform(get(MEMBERS + "/{id}/memberships", expiring.getId()).header("Authorization", bearer(admin2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].branchId").value(fx.gymA().branch1().branch().getId()));
        mockMvc.perform(get(MEMBERS + "/{id}", expiring.getId()).header("Authorization", bearer(admin2)))
                .andExpect(jsonPath("$.data.membershipState").value("EXPIRING"));
        mockMvc.perform(get("/api/v1/manage/renewals-due").param("days", "7").header("Authorization", bearer(admin2)))
                .andExpect(jsonPath("$.data.items[*].memberId", containsInAnyOrder(expiring.getId().intValue())))
                .andExpect(jsonPath("$.data.items[0].branchId").value(fx.gymA().branch2().branch().getId()));

        mockMvc.perform(get(MEMBERS + "/{id}/memberships", expiring.getId()).header("Authorization", bearer(admin1)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/manage/renewals-due").param("days", "7").header("Authorization", bearer(admin1)))
                .andExpect(jsonPath("$.data.items", hasSize(0)));
    }

    @Test
    @DisplayName("members and the Platform Admin cannot use member management")
    void roles() throws Exception {
        for (User user : List.of(active, createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            list(token).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/manage/renewals-due").header("Authorization", bearer(token))).andExpect(status().isForbidden());
            assign(token, expired, "{\"planId\": %d}".formatted(plan30.getId())).andExpect(status().isForbidden());
        }
        String body = list(owner).andReturn().getResponse().getContentAsString();
        assertThat((Integer) JsonPath.read(body, "$.data.totalItems")).isEqualTo(6);
    }
}
