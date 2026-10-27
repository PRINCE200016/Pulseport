package com.pulseport.membership;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 1 #9 (D66): renew on the same plan in one call. */
class RenewSameIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private String owner;
    private LocalDate today;
    private MembershipPlan monthly;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE);
        subscribeGym(fx.gymB().gym());
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        monthly = planRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500")).build());
    }

    private MemberMembership membership(User member, LocalDate end, MembershipStatus status) {
        return membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(monthly.getId()).startDate(end.minusDays(29)).endDate(end).status(status)
                .amount(new BigDecimal("1200")).build());
    }

    private ResultActions preview(String token, User member) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/manage/members/{id}/memberships/renew-same/preview", member.getId()).header("Authorization", token));
    }

    private ResultActions renew(String token, User member, String body) throws Exception {
        var request = post("/api/v1/manage/members/{id}/memberships/renew-same", member.getId()).header("Authorization", token);
        if (body != null) request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mockMvc.perform(request);
    }

    @Test
    @DisplayName("an active member renews from the day after the current end at the plan's current price; audited")
    void renewsActiveMember() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        membership(member, today.plusDays(10), MembershipStatus.ACTIVE);
        monthly.setPrice(new BigDecimal("1800"));
        planRepository.save(monthly);

        // The preview shows exactly what the renewal then does
        preview(owner, member).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planId").value(monthly.getId()))
                .andExpect(jsonPath("$.data.planName").value(monthly.getName()))
                .andExpect(jsonPath("$.data.price").value(1800))
                .andExpect(jsonPath("$.data.startDate").value(today.plusDays(11).toString()))
                .andExpect(jsonPath("$.data.endDate").value(today.plusDays(40).toString()));
        assertThat(membershipRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId())).as("preview saves nothing").hasSize(1);

        String id = renew(owner, member, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Membership renewed"))
                .andExpect(jsonPath("$.data.planId").value(monthly.getId()))
                .andExpect(jsonPath("$.data.startDate").value(today.plusDays(11).toString()))
                .andExpect(jsonPath("$.data.endDate").value(today.plusDays(40).toString()))
                .andExpect(jsonPath("$.data.amount").value(1800))
                .andReturn().getResponse().getContentAsString();
        assertThat(id).contains("\"status\":\"ACTIVE\"");
        assertThat(auditLogRepository.findAll()).filteredOn(a -> "MEMBERSHIP_ASSIGNED".equals(a.getAction())
                        && fx.gymA().gym().getId().equals(a.getGymId()))
                .extracting(AuditLog::getDetails).anySatisfy(d -> assertThat(d).containsEntry("memberId", member.getId().intValue()));

        // An explicit amount wins
        renew(owner, member, "{\"amount\": 999, \"notes\": \"Festival offer\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(999))
                .andExpect(jsonPath("$.data.startDate").value(today.plusDays(41).toString()));
    }

    @Test
    @DisplayName("a lapsed member renews from today; a frozen member from the end moved by the freeze")
    void lapsedAndFrozen() throws Exception {
        User lapsed = fx.gymA().branch1().members().get(0);
        membership(lapsed, today.minusDays(5), MembershipStatus.EXPIRED);
        renew(owner, lapsed, "{}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.startDate").value(today.toString()));

        User frozen = fx.gymA().branch1().members().get(1);
        membership(frozen, today.plusDays(20), MembershipStatus.ACTIVE);
        mockMvc.perform(post("/api/v1/manage/members/{id}/freeze", frozen.getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"days\": 10, \"reason\": \"Travel\"}"))
                .andExpect(status().isCreated());
        renew(owner, frozen, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.startDate").value(today.plusDays(31).toString()));
    }

    @Test
    @DisplayName("no earlier membership, a plan no longer offered, scope and roles")
    void refusals() throws Exception {
        User never = fx.gymA().branch1().members().get(0);
        renew(owner, never, null).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"))
                .andExpect(jsonPath("$.message").value("No earlier membership to renew; choose a plan"));
        preview(owner, never).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("No earlier membership to renew; choose a plan"));

        User retired = fx.gymA().branch1().members().get(1);
        membership(retired, today.plusDays(3), MembershipStatus.ACTIVE);
        monthly.setActive(false);
        planRepository.save(monthly);
        renew(owner, retired, null).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("The plan " + monthly.getName() + " is no longer offered; choose a plan"));
        preview(owner, retired).andExpect(status().isUnprocessableEntity());
        monthly.setActive(true);
        planRepository.save(monthly);

        // Branch 2's admin cannot renew a branch 1 member; gym B's owner cannot either; members cannot call it
        renew(bearer(accessTokenFor(fx.gymA().branch2().admin())), retired, null).andExpect(status().isNotFound());
        renew(bearer(accessTokenFor(fx.gymB().owner())), retired, null).andExpect(status().isNotFound());
        preview(bearer(accessTokenFor(fx.gymA().branch2().admin())), retired).andExpect(status().isNotFound());
        preview(bearer(accessTokenFor(retired)), retired).andExpect(status().isForbidden());
        renew(bearer(accessTokenFor(retired)), retired, null).andExpect(status().isForbidden());
        renew(bearer(accessTokenFor(fx.gymA().branch1().admin())), retired, "{\"amount\": -5}").andExpect(status().isBadRequest());
        renew(bearer(accessTokenFor(fx.gymA().branch1().admin())), retired, null).andExpect(status().isCreated());
    }
}
