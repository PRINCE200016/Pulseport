package com.pulseport.attendance;

import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.3: members check themselves in with the branch check-in QR; staff see members at risk. */
class SelfCheckInIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private AttendanceRepository attendanceRepository;

    private TenantFixture fx;
    private Branch branch1;
    private Branch branch2;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.SELF_CHECK_IN);
        branch1 = enable(fx.gymA().branch1().branch());
        branch2 = enable(fx.gymA().branch2().branch());
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
    }

    private Branch enable(Branch branch) {
        branch.setAttendanceEnabled(true);
        return branchRepository.save(branch);
    }

    private void cover(User member, AccessType access) {
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(access)
                .branchId(access == AccessType.SINGLE_BRANCH ? member.getBranchId() : null).name(unique("Plan"))
                .durationDays(30).price(BigDecimal.TEN).build());
        membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(today.minusDays(5)).endDate(today.plusDays(25))
                .status(MembershipStatus.ACTIVE).build());
    }

    private ResultActions checkIn(User member, String token) throws Exception {
        return mockMvc.perform(post("/api/v1/me/check-in").header("Authorization", bearer(accessTokenFor(member)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\": \"%s\"}".formatted(token)));
    }

    @Test
    @DisplayName("a covered member checks in once a day; a second scan returns the first visit; staff see a SELF visit")
    void checkInOnceADay() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        cover(member, AccessType.SINGLE_BRANCH);
        checkIn(member, branch1.getCheckinToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alreadyCheckedIn").value(false))
                .andExpect(jsonPath("$.data.branchName").value(branch1.getName()))
                .andExpect(jsonPath("$.message").value("Checked in"));
        checkIn(member, branch1.getCheckinToken())
                .andExpect(jsonPath("$.data.alreadyCheckedIn").value(true))
                .andExpect(jsonPath("$.message").value("Already checked in today"));
        assertThat(attendanceRepository.findAll()).filteredOn(a -> a.getMemberId().equals(member.getId()))
                .singleElement().extracting(Attendance::getMethod).isEqualTo(AttendanceMethod.SELF);
        mockMvc.perform(get("/api/v1/manage/attendance").param("branchId", String.valueOf(branch1.getId()))
                        .header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(jsonPath("$.data.items[0].method").value("SELF"));
    }

    @Test
    @DisplayName("refusals: another gym's code 404, no current membership, another branch on a single-branch plan, attendance off")
    void refusals() throws Exception {
        User member = fx.gymA().branch1().members().get(0);
        checkIn(member, branch1.getCheckinToken()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Your membership is not active. Renew at the front desk to check in."));
        cover(member, AccessType.SINGLE_BRANCH);
        checkIn(member, fx.gymB().branch1().branch().getCheckinToken()).andExpect(status().isNotFound());
        checkIn(member, "unknown-token").andExpect(status().isNotFound());
        checkIn(member, branch2.getCheckinToken()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Your membership is for another branch"));

        // An all-branches plan opens every branch of the gym
        User roamer = fx.gymA().branch1().members().get(1);
        cover(roamer, AccessType.ALL_BRANCHES);
        checkIn(roamer, branch2.getCheckinToken()).andExpect(status().isOk());

        branch1.setAttendanceEnabled(false);
        branchRepository.save(branch1);
        checkIn(member, branch1.getCheckinToken()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("This branch does not record visits right now"));
    }

    @Test
    @DisplayName("at risk: visited before but quiet for the chosen days; a Branch Admin sees only their branch")
    void atRisk() throws Exception {
        User quiet = fx.gymA().branch1().members().get(0);
        User regular = fx.gymA().branch1().members().get(1);
        User otherBranch = fx.gymA().branch2().members().get(0);
        for (User m : new User[]{quiet, regular, otherBranch}) cover(m, AccessType.SINGLE_BRANCH);
        visit(quiet, branch1, 20);
        visit(regular, branch1, 20);
        visit(regular, branch1, 2);
        visit(otherBranch, branch2, 30);

        String owner = bearer(accessTokenFor(fx.gymA().owner()));
        mockMvc.perform(get("/api/v1/manage/attendance/at-risk").header("Authorization", owner))
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].memberId").value(otherBranch.getId()))
                .andExpect(jsonPath("$.data[1].memberId").value(quiet.getId()))
                .andExpect(jsonPath("$.data[1].daysSinceLastVisit").value(20));
        mockMvc.perform(get("/api/v1/manage/attendance/at-risk").param("days", "25").header("Authorization", owner))
                .andExpect(jsonPath("$.data", hasSize(1)));
        mockMvc.perform(get("/api/v1/manage/attendance/at-risk").header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin()))))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].memberId").value(quiet.getId()));
        mockMvc.perform(get("/api/v1/manage/attendance/at-risk").header("Authorization", bearer(accessTokenFor(fx.gymB().owner()))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }

    @Test
    @DisplayName("check-in QR: PNG and poster for staff in scope; other branch 404 for a Branch Admin; feature off 403")
    void qr() throws Exception {
        String owner = bearer(accessTokenFor(fx.gymA().owner()));
        mockMvc.perform(get("/api/v1/manage/branches/{id}/checkin-qr", branch1.getId()).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG));
        mockMvc.perform(get("/api/v1/manage/branches/{id}/checkin-poster", branch1.getId()).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF));
        mockMvc.perform(get("/api/v1/manage/branches/{id}/checkin-qr", branch2.getId())
                        .header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin()))))
                .andExpect(status().isNotFound());
        assertThat(branch1.getCheckinToken()).isNotEqualTo(branch1.getMemberQrToken()).hasSize(64);

        subscribeGym(fx.gymA().gym(), PlanFeature.ENQUIRIES);
        mockMvc.perform(get("/api/v1/manage/branches/{id}/checkin-qr", branch1.getId()).header("Authorization", owner))
                .andExpect(status().isForbidden());
        User member = fx.gymA().branch1().members().get(0);
        cover(member, AccessType.SINGLE_BRANCH);
        checkIn(member, branch1.getCheckinToken()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }

    private void visit(User member, Branch branch, int daysAgo) {
        attendanceRepository.save(Attendance.builder().gymId(branch.getGymId()).branchId(branch.getId()).memberId(member.getId())
                .checkInAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS)).build());
    }
}
