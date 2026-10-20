package com.pulseport.membership;

import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.4 membership freeze: date shifts, limits, early end, check-in block, scope and the FREEZE feature. */
class FreezeIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private User member;
    private String owner;
    private LocalDate today;
    private MemberMembership current;
    private MemberMembership next;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE, PlanFeature.SELF_CHECK_IN);
        member = fx.gymA().branch1().members().get(0);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(BigDecimal.TEN).build());
        current = membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(today.minusDays(10)).endDate(today.plusDays(19))
                .status(MembershipStatus.ACTIVE).build());
        next = membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(today.plusDays(20)).endDate(today.plusDays(49))
                .status(MembershipStatus.ACTIVE).build());
    }

    private ResultActions freeze(String token, Long memberId, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/manage/members/{id}/freeze", memberId).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    @DisplayName("freezing moves the current and the next membership; ending early gives the unused days back")
    void freezeAndUnfreeze() throws Exception {
        freeze(owner, member.getId(), "{\"days\": 10, \"reason\": \"Travelling to Delhi\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.state").value("RUNNING"))
                .andExpect(jsonPath("$.data.endDate").value(today.plusDays(9).toString()))
                .andExpect(jsonPath("$.data.membershipEnd").value(today.plusDays(29).toString()));
        assertThat(membershipRepository.findById(next.getId()).orElseThrow().getStartDate()).isEqualTo(today.plusDays(30));

        mockMvc.perform(get("/api/v1/manage/members/{id}", member.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.data.freeze.state").value("RUNNING"))
                .andExpect(jsonPath("$.data.paidUntil").value(today.plusDays(59).toString()));
        mockMvc.perform(get("/api/v1/me/membership").header("Authorization", bearer(accessTokenFor(member))))
                .andExpect(jsonPath("$.data.frozenUntil").value(today.plusDays(9).toString()));

        // Ended on the first day: all ten days come back (today counts as unfrozen)
        mockMvc.perform(post("/api/v1/manage/members/{id}/unfreeze", member.getId()).header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.daysReturned").value(10))
                .andExpect(jsonPath("$.data.state").value("ENDED"));
        assertThat(membershipRepository.findById(current.getId()).orElseThrow().getEndDate()).isEqualTo(today.plusDays(19));
        assertThat(membershipRepository.findById(next.getId()).orElseThrow().getStartDate()).isEqualTo(today.plusDays(20));
        mockMvc.perform(get("/api/v1/manage/members/{id}/freezes", member.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.data", hasSize(1)));
        mockMvc.perform(post("/api/v1/manage/members/{id}/unfreeze", member.getId()).header("Authorization", owner))
                .andExpect(status().isUnprocessableEntity());
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("MEMBER", member.getId()))
                .extracting(AuditLog::getAction).contains("MEMBERSHIP_FROZEN", "MEMBERSHIP_UNFROZEN");
    }

    @Test
    @DisplayName("limits: 7-90 days, start within 30 days, at most two freezes and 90 days per membership, no overlap")
    void limits() throws Exception {
        freeze(owner, member.getId(), "{\"days\": 5, \"reason\": \"x\"}").andExpect(status().isBadRequest());
        freeze(owner, member.getId(), "{\"days\": 10, \"reason\": \"x\", \"startDate\": \"%s\"}".formatted(today.minusDays(1)))
                .andExpect(status().isBadRequest());
        freeze(owner, member.getId(), "{\"days\": 10, \"reason\": \"x\", \"startDate\": \"%s\"}".formatted(today.plusDays(31)))
                .andExpect(status().isBadRequest());

        freeze(owner, member.getId(), "{\"days\": 25, \"reason\": \"Exams\"}").andExpect(status().isCreated());
        // Overlapping the running freeze
        freeze(owner, member.getId(), "{\"days\": 10, \"reason\": \"Overlap\", \"startDate\": \"%s\"}".formatted(today.plusDays(5)))
                .andExpect(status().isConflict());
        // 25 + 66 would pass 90 frozen days
        freeze(owner, member.getId(), "{\"days\": 66, \"reason\": \"Surgery\", \"startDate\": \"%s\"}".formatted(today.plusDays(25)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("days"));
        freeze(owner, member.getId(), "{\"days\": 60, \"reason\": \"Surgery\", \"startDate\": \"%s\"}".formatted(today.plusDays(25)))
                .andExpect(status().isCreated());
        // A third freeze on the same membership
        freeze(owner, member.getId(), "{\"days\": 7, \"reason\": \"Third\", \"startDate\": \"%s\"}".formatted(today.plusDays(30)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("a frozen member cannot check in at the desk or with the QR")
    void frozenCannotCheckIn() throws Exception {
        Branch branch = fx.gymA().branch1().branch();
        branch.setAttendanceEnabled(true);
        branchRepository.save(branch);
        member.setUserCode("GYMX-" + member.getId());
        member = userRepository.save(member);
        freeze(owner, member.getId(), "{\"days\": 7, \"reason\": \"Injury\"}").andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/me/check-in").header("Authorization", bearer(accessTokenFor(member)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\": \"%s\"}".formatted(branch.getCheckinToken())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("The membership is frozen until " + today.plusDays(6)));
        mockMvc.perform(post("/api/v1/manage/attendance/check-in").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberCode\": \"%s\", \"branchId\": %d}".formatted(member.getUserCode(), branch.getId())))
                .andExpect(status().isUnprocessableEntity());
        assertThat(attendanceRepository.findAll()).noneMatch(a -> a.getMemberId().equals(member.getId()));
    }

    @Test
    @DisplayName("scope and feature: another branch's member is 404 for a Branch Admin; no FREEZE is 403")
    void scopeAndFeature() throws Exception {
        String admin2 = bearer(accessTokenFor(fx.gymA().branch2().admin()));
        freeze(admin2, member.getId(), "{\"days\": 7, \"reason\": \"x\"}").andExpect(status().isNotFound());
        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        freeze(ownerB, member.getId(), "{\"days\": 7, \"reason\": \"x\"}").andExpect(status().isNotFound());
        String member2 = bearer(accessTokenFor(fx.gymA().branch1().members().get(1)));
        freeze(member2, member.getId(), "{\"days\": 7, \"reason\": \"x\"}").andExpect(status().isForbidden());

        subscribeGym(fx.gymA().gym(), PlanFeature.ENQUIRIES);
        freeze(owner, member.getId(), "{\"days\": 7, \"reason\": \"x\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }
}
