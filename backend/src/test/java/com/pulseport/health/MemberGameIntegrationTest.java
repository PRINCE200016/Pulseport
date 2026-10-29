package com.pulseport.health;

import com.pulseport.attendance.Attendance;
import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.auth.User;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D87: GET /me/game from existing data (logs, weights, visits), only the caller's own, members only. */
class MemberGameIntegrationTest extends IntegrationTestSupport {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AttendanceRepository attendanceRepository;

    private TenantFixture fx;
    private User member;
    private ZoneId zone;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        member = fx.gymA().branch1().members().get(0);
        zone = ZoneId.of(fx.gymA().gym().getTimezone());
        today = LocalDate.now(zone);
    }

    private void log(LocalDate date, Integer steps, Integer sleepMinutes, Integer water, Integer mood) {
        jdbc.update("INSERT INTO daily_health_logs (gym_id, branch_id, member_id, log_date, steps, sleep_minutes, water_glasses, mood) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", member.getGymId(), member.getBranchId(), member.getId(), Date.valueOf(date),
                steps, sleepMinutes, water, mood);
    }

    private void visit(LocalDate date) {
        attendanceRepository.save(Attendance.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .checkInAt(date.atStartOfDay(zone).plusMinutes(30).toInstant()).build());
    }

    @Test
    @DisplayName("XP, level, week, today, streak and 30-day stats from logs, weights and visits")
    void game() throws Exception {
        log(today, 9000, 420, 8, 4);                       // steps 30 + water 20 + sleep 10 + mood 5 = 65
        visit(today);                                      // + 50 -> today 115
        log(today.minusDays(1), 1000, null, null, null);   // no XP
        jdbc.update("INSERT INTO weight_logs (gym_id, branch_id, member_id, log_date, weight_kg) VALUES (?, ?, ?, ?, 70.0)",
                member.getGymId(), member.getBranchId(), member.getId(), Date.valueOf(today.minusDays(1))); // + 10
        visit(today.minusDays(2));                         // 50
        visit(today.minusDays(40));                        // 50, outside the 30-day stats
        Map<LocalDate, Integer> xp = Map.of(today, 115, today.minusDays(1), 10, today.minusDays(2), 50, today.minusDays(40), 50);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        int week = xp.entrySet().stream().filter(e -> !e.getKey().isBefore(monday)).mapToInt(Map.Entry::getValue).sum();

        mockMvc.perform(get("/api/v1/me/game").header("Authorization", bearer(accessTokenFor(member))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.xp").value(225))
                .andExpect(jsonPath("$.data.level").value(2))
                .andExpect(jsonPath("$.data.levelStartXp").value(100))
                .andExpect(jsonPath("$.data.nextLevelXp").value(300))
                .andExpect(jsonPath("$.data.todayXp").value(115))
                .andExpect(jsonPath("$.data.weekXp").value(week))
                .andExpect(jsonPath("$.data.streakDays").value(3))
                .andExpect(jsonPath("$.data.stats.strength").value(0))
                .andExpect(jsonPath("$.data.stats.stamina").value(63))       // (9000 + 1000) / 2 of 8000 (default goal)
                .andExpect(jsonPath("$.data.stats.consistency").value(10))   // 2 visit days × 5
                .andExpect(jsonPath("$.data.stats.recovery").value(93))      // 420 of 450
                .andExpect(jsonPath("$.data.stats.hydration").value(100));   // 8 of 8
    }

    @Test
    @DisplayName("another member sees only their own (empty) game; staff get 403")
    void ownOnly() throws Exception {
        log(today, 9000, 420, 8, 4);
        visit(today);
        mockMvc.perform(get("/api/v1/me/game").header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().members().get(1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.xp").value(0))
                .andExpect(jsonPath("$.data.level").value(1))
                .andExpect(jsonPath("$.data.levelStartXp").value(0))
                .andExpect(jsonPath("$.data.nextLevelXp").value(100))
                .andExpect(jsonPath("$.data.streakDays").value(0))
                .andExpect(jsonPath("$.data.stats.stamina").value(0))
                .andExpect(jsonPath("$.data.stats.consistency").value(0));
        mockMvc.perform(get("/api/v1/me/game").header("Authorization", bearer(accessTokenFor(fx.gymB().branch1().members().get(0)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.xp").value(0));
        mockMvc.perform(get("/api/v1/me/game").header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/me/game").header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().admin()))))
                .andExpect(status().isForbidden());
    }
}
