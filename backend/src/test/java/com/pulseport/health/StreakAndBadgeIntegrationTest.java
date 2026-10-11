package com.pulseport.health;

import com.pulseport.auth.User;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.notification.NotificationType;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.1: streaks on /me/home and /me/badges, badge awarding on log save, weekly summary, isolation. */
class StreakAndBadgeIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private WorkoutTypeRepository workoutTypeRepository;
    @Autowired private DailyHealthLogRepository dailyRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private NotificationRepository notificationRepository;

    private TenantFixture fx;
    private User member;
    private String token;
    private Long workoutType;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        member = fx.gymA().branch1().members().get(0);
        token = accessTokenFor(member);
        consent(token);
        workoutType = workoutTypeRepository.findByActiveTrueOrderByNameAsc().get(0).getId();
    }

    private void consent(String t) throws Exception {
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", bearer(t))
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthDataConsent\": true}")).andExpect(status().isOk());
    }

    private ResultActions saveDay(LocalDate date, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/me/logs/daily/{date}", date).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
    }

    private ResultActions get(String path, String t) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path)
                .header("Authorization", bearer(t)));
    }

    /** A log written directly, e.g. older than the 7-day edit window. */
    private void oldLog(User m, LocalDate date, Integer steps) {
        dailyRepository.save(DailyHealthLog.builder().gymId(m.getGymId()).branchId(m.getBranchId()).memberId(m.getId())
                .logDate(date).steps(steps).createdAt(Instant.now()).build());
    }

    private long badgeNotifications(User m) {
        return notificationRepository.findByUserId(m.getId(), PageRequest.of(0, 100)).getContent().stream()
                .filter(n -> n.getType() == NotificationType.BADGE_EARNED).count();
    }

    @Test
    @DisplayName("before any log: streak 0 on Home, every badge locked with how to earn it")
    void nothingYet() throws Exception {
        get("/api/v1/me/home", token).andExpect(status().isOk()).andExpect(jsonPath("$.data.streak").value(0));
        get("/api/v1/me/badges", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentStreak").value(0))
                .andExpect(jsonPath("$.data.longestStreak").value(0))
                .andExpect(jsonPath("$.data.earned", hasSize(0)))
                .andExpect(jsonPath("$.data.locked", hasSize(BadgeCode.values().length)))
                .andExpect(jsonPath("$.data.locked[0].code").value("FIRST_LOG"))
                .andExpect(jsonPath("$.data.locked[0].howToEarn", notNullValue()));
    }

    @Test
    @DisplayName("three days in a row: streak 3, FIRST_LOG and STREAK_3 earned once each with one in-app notification")
    void threeDayStreak() throws Exception {
        saveDay(TODAY.minusDays(2), "{\"steps\": 4000}");
        saveDay(TODAY.minusDays(1), "{\"steps\": 4000}");
        saveDay(TODAY, "{\"steps\": 4000}");
        saveDay(TODAY, "{\"steps\": 4500}"); // re-saving awards nothing twice

        get("/api/v1/me/home", token).andExpect(jsonPath("$.data.streak").value(3));
        get("/api/v1/me/badges", token)
                .andExpect(jsonPath("$.data.currentStreak").value(3))
                .andExpect(jsonPath("$.data.longestStreak").value(3))
                .andExpect(jsonPath("$.data.earned", hasSize(2)))
                .andExpect(jsonPath("$.data.earned[0].code").value("FIRST_LOG"))
                .andExpect(jsonPath("$.data.earned[0].earnedAt", notNullValue()))
                .andExpect(jsonPath("$.data.earned[1].code").value("STREAK_3"))
                .andExpect(jsonPath("$.data.locked[*].code", not(hasItem("STREAK_3"))))
                .andExpect(jsonPath("$.data.locked[*].code", hasItem("STREAK_7")));
        assertThat(badgeNotifications(member)).isEqualTo(2);
    }

    @Test
    @DisplayName("today not logged keeps yesterday's streak; a missed day shows 0 even before the daily job runs")
    void streakOnHome() throws Exception {
        saveDay(TODAY.minusDays(2), "{\"steps\": 100}");
        saveDay(TODAY.minusDays(1), "{\"steps\": 100}");
        get("/api/v1/me/home", token).andExpect(jsonPath("$.data.streak").value(2));

        User other = fx.gymA().branch1().members().get(1);
        String otherToken = accessTokenFor(other);
        consent(otherToken);
        oldLog(other, TODAY.minusDays(3), 100);
        oldLog(other, TODAY.minusDays(2), 100);
        MemberProfile profile = memberProfileRepository.findById(other.getId()).orElseThrow();
        profile.setCurrentStreak(2);
        profile.setLongestStreak(2);
        memberProfileRepository.save(profile);
        get("/api/v1/me/home", otherToken).andExpect(jsonPath("$.data.streak").value(0));
        get("/api/v1/me/badges", otherToken).andExpect(jsonPath("$.data.currentStreak").value(0))
                .andExpect(jsonPath("$.data.longestStreak").value(2));
    }

    @Test
    @DisplayName("back-filling a missed day within the edit window restores the streak (D18)")
    void backfill() throws Exception {
        saveDay(TODAY.minusDays(3), "{\"steps\": 100}");
        saveDay(TODAY.minusDays(1), "{\"steps\": 100}");
        saveDay(TODAY, "{\"steps\": 100}");
        get("/api/v1/me/home", token).andExpect(jsonPath("$.data.streak").value(2));
        saveDay(TODAY.minusDays(2), "{\"steps\": 100}");
        get("/api/v1/me/badges", token).andExpect(jsonPath("$.data.currentStreak").value(4))
                .andExpect(jsonPath("$.data.longestStreak").value(4));
    }

    @Test
    @DisplayName("STEPS_10K, COMEBACK after 7+ inactive days and WORKOUT_20 are awarded when logs are saved")
    void otherBadges() throws Exception {
        oldLog(member, TODAY.minusDays(20), 3000);
        saveDay(TODAY, "{\"steps\": 10000}");
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/v1/me/workouts").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"date\": \"%s\", \"workoutTypeId\": %d, \"durationMinutes\": 10}".formatted(TODAY, workoutType)))
                    .andExpect(status().isCreated());
        }
        get("/api/v1/me/badges", token)
                .andExpect(jsonPath("$.data.earned[*].code", hasItem("STEPS_10K")))
                .andExpect(jsonPath("$.data.earned[*].code", hasItem("COMEBACK")))
                .andExpect(jsonPath("$.data.earned[*].code", hasItem("WORKOUT_20")))
                .andExpect(jsonPath("$.data.earned[*].code", hasItem("FIRST_LOG")))
                .andExpect(jsonPath("$.data.earned", hasSize(4)));
    }

    @Test
    @DisplayName("a member never sees another member's badges or streak")
    void isolation() throws Exception {
        saveDay(TODAY.minusDays(1), "{\"steps\": 12000}");
        saveDay(TODAY, "{\"steps\": 12000}");
        for (User other : new User[]{fx.gymA().branch1().members().get(1), fx.gymB().branch1().members().get(0)}) {
            String otherToken = accessTokenFor(other);
            get("/api/v1/me/badges", otherToken).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.earned", hasSize(0)))
                    .andExpect(jsonPath("$.data.currentStreak").value(0));
            get("/api/v1/me/home", otherToken).andExpect(jsonPath("$.data.streak").value(0));
        }
        get("/api/v1/me/badges", accessTokenFor(fx.gymA().branch1().admin())).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("weekly summary: current week Monday to today, last week Monday to Sunday; unknown week is 400")
    void weeklySummary() throws Exception {
        LocalDate monday = TODAY.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        saveDay(TODAY, "{\"steps\": 9000, \"sleepMinutes\": 480, \"waterGlasses\": 8}");
        mockMvc.perform(post("/api/v1/me/workouts").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"%s\", \"workoutTypeId\": %d, \"durationMinutes\": 30}".formatted(TODAY, workoutType)));
        oldLog(member, monday.minusDays(3), 6000);
        oldLog(member, monday.minusDays(4), 4000);

        get("/api/v1/me/weekly-summary", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.week").value("current"))
                .andExpect(jsonPath("$.data.from").value(monday.toString()))
                .andExpect(jsonPath("$.data.to").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.loggedDays").value(1))
                .andExpect(jsonPath("$.data.totalSteps").value(9000))
                .andExpect(jsonPath("$.data.workouts").value(1))
                .andExpect(jsonPath("$.data.workoutMinutes").value(30))
                .andExpect(jsonPath("$.data.goalDays.steps").value(1))
                .andExpect(jsonPath("$.data.currentStreak").value(1));
        get("/api/v1/me/weekly-summary?week=last", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.from").value(monday.minusWeeks(1).toString()))
                .andExpect(jsonPath("$.data.to").value(monday.minusDays(1).toString()))
                .andExpect(jsonPath("$.data.loggedDays").value(2))
                .andExpect(jsonPath("$.data.totalSteps").value(10000))
                .andExpect(jsonPath("$.data.averages.steps").value(5000))
                .andExpect(jsonPath("$.data.workouts").value(0));
        get("/api/v1/me/weekly-summary?week=next", token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("week"));
    }
}
