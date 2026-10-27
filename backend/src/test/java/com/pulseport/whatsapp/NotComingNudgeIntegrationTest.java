package com.pulseport.whatsapp;

import com.pulseport.attendance.Attendance;
import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 2 #8 (D77): the not-coming KPI list as a WhatsApp list in the member's language, one nudge a day. */
class NotComingNudgeIntegrationTest extends IntegrationTestSupport {

    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private MemberMembershipRepository membershipRepository;
    @Autowired private AttendanceRepository attendanceRepository;

    @Test
    @DisplayName("not-coming rows carry phone, language and a ready message; the nudge is recorded once per member per day")
    void nudge() throws Exception {
        TenantFixture fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.WHATSAPP_TOOLS);
        LocalDate today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        User member = fx.gymA().branch1().members().get(0);
        member.setFullName("Sunita Verma");
        member.setPhone("9876543101");
        member.setUiLanguage("hi");
        userRepository.save(member);
        MembershipPlan plan = planRepository.save(MembershipPlan.builder().gymId(member.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(BigDecimal.TEN).build());
        membershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(today.minusDays(10)).endDate(today.plusDays(19))
                .status(MembershipStatus.ACTIVE).build());
        attendanceRepository.save(Attendance.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .checkInAt(Instant.now().minus(9, ChronoUnit.DAYS)).checkOutAt(Instant.now().minus(9, ChronoUnit.DAYS).plusSeconds(3600))
                .build());
        String owner = bearer(accessTokenFor(fx.gymA().owner()));
        String row = "$.data.items[?(@.targetId == %d)]".formatted(member.getId());

        mockMvc.perform(get("/api/v1/manage/attendance/not-coming").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.memberId == %d)].uiLanguage".formatted(member.getId())).value("hi"));
        mockMvc.perform(get("/api/v1/manage/whatsapp/lists/NOT_COMING").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath(row + ".phone").value("9876543101"))
                .andExpect(jsonPath(row + ".language").value("HINDI"))
                .andExpect(jsonPath(row + ".refKey").value("d" + today))
                .andExpect(jsonPath(row + ".message").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.startsWith("नमस्ते Sunita"))))
                .andExpect(jsonPath(row + ".sentAt").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())));

        String body = "{\"kind\": \"NOT_COMING\", \"targetId\": %d, \"refKey\": \"d%s\"}".formatted(member.getId(), today);
        mockMvc.perform(post("/api/v1/manage/whatsapp/sends").header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/manage/whatsapp/sends").header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/manage/whatsapp/lists/NOT_COMING").header("Authorization", owner))
                .andExpect(jsonPath(row + ".sentAt").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.notNullValue())));
        mockMvc.perform(get("/api/v1/manage/whatsapp/summary").header("Authorization", owner))
                .andExpect(jsonPath("$.data.counts.NOT_COMING").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }
}
