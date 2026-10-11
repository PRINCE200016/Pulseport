package com.pulseport.health;

import com.pulseport.auth.User;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M3.3: the staff activity view: averages, D14 sleep privacy, D5 scope after a transfer. */
class StaffHealthIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final String HEALTH = "/api/v1/manage/members/{id}/health";

    @Autowired private DailyHealthLogRepository dailyRepository;
    @Autowired private WorkoutLogRepository workoutRepository;
    @Autowired private WeightLogRepository weightRepository;
    @Autowired private WorkoutTypeRepository workoutTypeRepository;

    private TenantFixture fx;
    private User member;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        member = fx.gymA().branch1().members().get(0);
        Long typeId = workoutTypeRepository.findByActiveTrueOrderByNameAsc().get(0).getId();
        day(TODAY.minusDays(1), 8000, 420, 8, 600);
        day(TODAY.minusDays(3), 4000, 360, 4, 300);
        workoutRepository.save(WorkoutLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(TODAY.minusDays(1)).workoutTypeId(typeId).durationMinutes((short) 45).caloriesBurned(200).build());
        weightRepository.save(WeightLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(TODAY.minusDays(3)).weightKg(new BigDecimal("78.4")).build());
    }

    private void day(LocalDate date, int steps, int sleepMinutes, int water, int calories) {
        dailyRepository.save(DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(date).steps(steps).sleepMinutes(sleepMinutes)
                .sleepStart(Instant.parse("2026-01-01T17:30:00Z")).sleepEnd(Instant.parse("2026-01-02T00:30:00Z"))
                .waterGlasses((short) water).totalCaloriesBurned(calories).build());
    }

    @Test
    @DisplayName("series and averages for the default 30 days; sleep appears only as an average (D14)")
    void activityView() throws Exception {
        String body = mockMvc.perform(get(HEALTH, member.getId()).header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days", hasSize(30)))
                .andExpect(jsonPath("$.data.to").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.averages.loggedDays").value(2))
                .andExpect(jsonPath("$.data.averages.steps").value(6000))
                .andExpect(jsonPath("$.data.averages.sleepMinutes").value(390))
                .andExpect(jsonPath("$.data.averages.waterGlasses").value(6))
                .andExpect(jsonPath("$.data.recentWorkouts", hasSize(1)))
                .andExpect(jsonPath("$.data.recentWorkouts[0].durationMinutes").value(45))
                .andExpect(jsonPath("$.data.weights[0].weightKg").value(78.4))
                .andExpect(jsonPath("$.data.days[28].steps").value(8000))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("sleepStart").doesNotContain("sleepEnd");
        assertThat(body.replace("\"averages\":{", "")).doesNotContainPattern("\"days\":\\[[^\\]]*sleepMinutes");
    }

    @Test
    @DisplayName("a Branch Admin sees members of their branch only; after a transfer the new branch sees the whole history (D5)")
    void scopeFollowsTheMember() throws Exception {
        String admin1 = accessTokenFor(fx.gymA().branch1().admin());
        String admin2 = accessTokenFor(fx.gymA().branch2().admin());
        mockMvc.perform(get(HEALTH, member.getId()).header("Authorization", bearer(admin1))).andExpect(status().isOk());
        mockMvc.perform(get(HEALTH, member.getId()).header("Authorization", bearer(admin2))).andExpect(status().isNotFound());
        mockMvc.perform(get(HEALTH, member.getId()).header("Authorization", bearer(accessTokenFor(fx.gymB().owner()))))
                .andExpect(status().isNotFound());

        // Transfer simulation: the member now belongs to branch 2; old rows keep branch 1
        member.setBranchId(fx.gymA().branch2().branch().getId());
        userRepository.save(member);
        mockMvc.perform(get(HEALTH, member.getId()).header("Authorization", bearer(admin2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.averages.loggedDays").value(2))
                .andExpect(jsonPath("$.data.recentWorkouts", hasSize(1)));
        mockMvc.perform(get(HEALTH, member.getId()).header("Authorization", bearer(admin1))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ranges are limited to 92 days; members and the Platform Admin cannot use the view")
    void rangesAndRoles() throws Exception {
        String owner = accessTokenFor(fx.gymA().owner());
        mockMvc.perform(get(HEALTH, member.getId()).param("from", TODAY.minusDays(92).toString()).header("Authorization", bearer(owner)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(HEALTH, member.getId()).param("from", TODAY.minusDays(91).toString()).header("Authorization", bearer(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.days", hasSize(92)));
        mockMvc.perform(get(HEALTH, member.getId()).param("from", TODAY.toString()).param("to", TODAY.minusDays(1).toString())
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isBadRequest());
        for (User user : List.of(member, createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            mockMvc.perform(get(HEALTH, member.getId()).header("Authorization", bearer(accessTokenFor(user))))
                    .andExpect(status().isForbidden());
        }
    }
}
