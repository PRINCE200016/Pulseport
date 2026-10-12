package com.pulseport.member;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import jakarta.servlet.http.Cookie;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.5: branch transfers (spec 4.7, BR-08), D5 scope after the move, D26 sign-out on the next request. */
class MemberTransferIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private MemberBranchTransferRepository transferRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private Branch branch1;
    private Branch branch2;
    private String owner;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        branch1 = fx.gymA().branch1().branch();
        branch2 = fx.gymA().branch2().branch();
        owner = accessTokenFor(fx.gymA().owner());
    }

    private ResultActions transfer(String token, Long memberId, Long toBranchId, String reason) throws Exception {
        String body = "{\"toBranchId\": %s, \"reason\": %s}".formatted(toBranchId,
                reason == null ? "null" : "\"" + reason + "\"");
        return mockMvc.perform(post("/api/v1/owner/members/{id}/transfer", memberId).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void membership(User member, AccessType accessType, Long planBranchId) {
        MembershipPlan plan = membershipPlanRepository.save(MembershipPlan.builder().gymId(member.getGymId())
                .branchId(planBranchId).accessType(accessType).name(unique("Plan")).durationDays(30)
                .price(new BigDecimal("1000.00")).build());
        memberMembershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(TODAY.minusDays(5)).endDate(TODAY.plusDays(25))
                .status(MembershipStatus.ACTIVE).build());
    }

    @Test
    @DisplayName("transfer moves the member: scope follows the new branch, the member is signed out, history and audit are written")
    void transferMovesMember() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        memberProfileRepository.save(MemberProfile.builder().userId(member.getId()).gymId(member.getGymId())
                .branchId(branch1.getId()).build());
        membership(member, AccessType.ALL_BRANCHES, null);
        String memberToken = accessTokenFor(member);
        Cookie refresh = login(member.getEmail(), PASSWORD).andReturn().getResponse().getCookie("refreshToken");
        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        String admin2 = accessTokenFor(fx.gymA().branch2().admin());

        transfer(owner, member.getId(), branch2.getId(), "Moved closer to home")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newPlanRequired").value(false))
                .andExpect(jsonPath("$.data.currentPlanAccessType").value("ALL_BRANCHES"))
                .andExpect(jsonPath("$.data.transfer.memberId").value(member.getId()))
                .andExpect(jsonPath("$.data.transfer.fromBranchId").value(branch1.getId()))
                .andExpect(jsonPath("$.data.transfer.toBranchName").value(branch2.getName()))
                .andExpect(jsonPath("$.data.transfer.reason").value("Moved closer to home"))
                .andExpect(jsonPath("$.data.transfer.transferredBy").value(fx.gymA().owner().getId()));

        assertThat(userRepository.findById(member.getId()).orElseThrow().getBranchId()).isEqualTo(branch2.getId());
        assertThat(memberProfileRepository.findById(member.getId()).orElseThrow().getBranchId()).isEqualTo(branch2.getId());

        // D5: the old branch loses the member, the new one sees them and their memberships
        mockMvc.perform(get("/api/v1/manage/members/{id}", member.getId()).header("Authorization", bearer(admin1)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/manage/members/{id}", member.getId()).header("Authorization", bearer(admin2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.membershipState").value("ACTIVE"));
        mockMvc.perform(get("/api/v1/manage/members/{id}/memberships", member.getId()).header("Authorization", bearer(admin2)))
                .andExpect(status().isOk());

        // D26: the old token and the refresh cookie stop working; a new sign-in gets the new branch
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(memberToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_INVALID"))
                .andExpect(jsonPath("$.message").value("Your branch has changed. Please sign in again."));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(accessTokenFor(member))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchId").value(branch2.getId()));

        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("USER", member.getId()))
                .filteredOn(a -> a.getAction().equals("MEMBER_TRANSFERRED")).singleElement()
                .satisfies(a -> {
                    assertThat(a.getGymId()).isEqualTo(fx.gymA().gym().getId());
                    assertThat(a.getDetails()).containsEntry("reason", "Moved closer to home");
                });
    }

    @Test
    @DisplayName("a SINGLE_BRANCH plan of the old branch asks for a new plan; one of the target branch does not")
    void singleBranchPlanFlag() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        membership(member, AccessType.SINGLE_BRANCH, branch1.getId());
        transfer(owner, member.getId(), branch2.getId(), "Relocated")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newPlanRequired").value(true))
                .andExpect(jsonPath("$.data.currentPlanAccessType").value("SINGLE_BRANCH"));
        // Moving back: the plan covers branch 1 again
        transfer(owner, member.getId(), branch1.getId(), "Back home")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newPlanRequired").value(false));

        User noPlan = fx.gymA().branch1().members().get(1);
        transfer(owner, noPlan.getId(), branch2.getId(), "Relocated")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newPlanRequired").value(false))
                .andExpect(jsonPath("$.data.currentPlanName").doesNotExist());
    }

    @Test
    @DisplayName("same or inactive branch is 400 on toBranchId; another gym's member or branch is 404; reason is required")
    void validationAndIsolation() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        transfer(owner, member.getId(), branch1.getId(), "Same")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("toBranchId"));
        Branch closed = createBranch(fx.gymA().gym());
        closed.setStatus(BranchStatus.INACTIVE);
        branchRepository.save(closed);
        transfer(owner, member.getId(), closed.getId(), "Closed")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("toBranchId"));
        transfer(owner, member.getId(), branch2.getId(), " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        transfer(owner, member.getId(), null, "x")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("toBranchId"));

        transfer(owner, member.getId(), fx.gymB().branch1().branch().getId(), "Other gym").andExpect(status().isNotFound());
        transfer(owner, fx.gymB().branch1().members().get(0).getId(), branch2.getId(), "Other gym").andExpect(status().isNotFound());
        transfer(owner, fx.gymA().branch1().admin().getId(), branch2.getId(), "Not a member").andExpect(status().isNotFound());
        assertThat(userRepository.findById(member.getId()).orElseThrow().getBranchId()).isEqualTo(branch1.getId());
    }

    @Test
    @DisplayName("history: newest first, filters by member and branch, only the caller's gym")
    void history() throws Exception {
        User a = fx.gymA().branch1().members().get(0);
        User b = fx.gymA().branch2().members().get(0);
        transfer(owner, a.getId(), branch2.getId(), "First").andExpect(status().isOk());
        transfer(owner, b.getId(), branch1.getId(), "Second").andExpect(status().isOk());
        String ownerB = accessTokenFor(fx.gymB().owner());
        transfer(ownerB, fx.gymB().branch1().members().get(0).getId(), fx.gymB().branch2().branch().getId(), "Other gym")
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/owner/transfers").header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items[0].reason").value("Second"))
                .andExpect(jsonPath("$.data.items[0].memberName").value(b.getFullName()))
                .andExpect(jsonPath("$.data.items[0].transferredByName").value(fx.gymA().owner().getFullName()));
        mockMvc.perform(get("/api/v1/owner/transfers").param("memberId", a.getId().toString()).header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.items[*].reason", containsInAnyOrder("First")));
        mockMvc.perform(get("/api/v1/owner/transfers").param("branchId", branch1.getId().toString()).header("Authorization", bearer(owner)))
                .andExpect(jsonPath("$.data.totalItems").value(2));
        mockMvc.perform(get("/api/v1/owner/transfers").param("sort", "reason,asc").header("Authorization", bearer(owner)))
                .andExpect(status().isBadRequest());
        assertThat(transferRepository.count()).isGreaterThanOrEqualTo(3);
    }

    @Test
    @DisplayName("only the Gym Owner can transfer or list transfers")
    void roles() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        for (User user : List.of(fx.gymA().branch1().admin(), fx.gymA().branch2().admin(), member,
                createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            transfer(token, member.getId(), branch2.getId(), "No").andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/owner/transfers").header("Authorization", bearer(token))).andExpect(status().isForbidden());
        }
        assertThat(userRepository.findById(member.getId()).orElseThrow().getBranchId()).isEqualTo(branch1.getId());
    }
}
