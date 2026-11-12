package com.pulseport.health;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.attendance.Attendance;
import com.pulseport.attendance.AttendanceRepository;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D91/D92: the post-workout quick log, the suggestion, the body-part balance (member and staff) and the XP. */
class WorkoutQuickLogIntegrationTest extends IntegrationTestSupport {

    private static final String PLAN = """
            {"kind": "WORKOUT", "name": "%s", "workout": {"days": [
              {"name": "Push", "exercises": [{"name": "Bench Press", "sets": 4, "reps": "8-10"},
                                             {"name": "Squats", "sets": 3, "reps": "5"},
                                             {"name": "Mystery move", "sets": 2, "reps": "10"}]}]}}""";

    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private WorkoutLogRepository workoutRepository;

    private TenantFixture fx;
    private User member;
    private String token;
    private LocalDate today;
    private Map<String, Long> ids;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.WORKOUT_PLANS);
        member = fx.gymA().branch1().members().get(0);
        token = bearer(accessTokenFor(member));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"healthDataConsent\": true}")).andExpect(status().isOk());
        ids = exerciseRepository.findAll().stream().collect(Collectors.toMap(Exercise::getName, Exercise::getId));
    }

    private ResultActions log(String json) throws Exception {
        return mockMvc.perform(post("/api/v1/me/workouts").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    @Test
    @DisplayName("catalogue; quick log without type, with parts, effort and exercises; edit keeps or clears; validation")
    void quickLog() throws Exception {
        mockMvc.perform(get("/api/v1/me/exercises").param("bodyPart", "CHEST").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.name == 'Bench press')].nameHi").value("बेंच प्रेस"))
                .andExpect(jsonPath("$.data[?(@.name == 'Close-grip bench press')].bodyPart").value("ARMS"));
        mockMvc.perform(get("/api/v1/me/exercises").header("Authorization", token)).andExpect(jsonPath("$.data", hasSize(66)));

        long id = id(log("""
                {"date": "%s", "durationMinutes": 50, "bodyParts": ["CORE"], "effort": 4,
                 "exercises": [{"exerciseId": %d, "sets": 4, "reps": 8, "weightKg": 60.5}, {"exerciseId": %d}]}"""
                .formatted(today.minusDays(1), ids.get("Bench press"), ids.get("Lat pulldown")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.workoutTypeName").value("Weight training (general)"))
                .andExpect(jsonPath("$.data.effort").value(4))
                .andExpect(jsonPath("$.data.bodyParts", containsInAnyOrder("CHEST", "BACK", "CORE")))
                .andExpect(jsonPath("$.data.exercises[0].name").value("Bench press"))
                .andExpect(jsonPath("$.data.exercises[0].weightKg").value(60.5))
                .andExpect(jsonPath("$.data.exercises[1].sets").value(nullValue())));
        log("{\"date\": \"%s\", \"durationMinutes\": 20, \"bodyParts\": [\"CARDIO\"]}".formatted(today.minusDays(1)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.workoutTypeName").value("Cardio machines (elliptical)"));
        mockMvc.perform(get("/api/v1/me/logs/daily").param("date", today.minusDays(1).toString()).header("Authorization", token))
                .andExpect(jsonPath("$.data.workouts", hasSize(2)))
                .andExpect(jsonPath("$.data.workouts[0].exercises", hasSize(2)));

        mockMvc.perform(put("/api/v1/me/workouts/{id}", id).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"durationMinutes\": 55}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.exercises", hasSize(2))).andExpect(jsonPath("$.data.effort").value(4))
                .andExpect(jsonPath("$.data.workoutTypeName").value("Weight training (general)"));
        mockMvc.perform(put("/api/v1/me/workouts/{id}", id).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"durationMinutes\": 55, \"exercises\": [], \"bodyParts\": [\"LEGS\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.exercises", hasSize(0)))
                .andExpect(jsonPath("$.data.bodyParts", containsInAnyOrder("LEGS")));

        log("{\"date\": \"%s\", \"durationMinutes\": 30, \"exercises\": [{\"exerciseId\": 999999}]}".formatted(today))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("exercises"));
        log("{\"date\": \"%s\", \"durationMinutes\": 30, \"effort\": 6}".formatted(today)).andExpect(status().isBadRequest());
        log("{\"date\": \"%s\", \"durationMinutes\": 30, \"exercises\": [{\"exerciseId\": %d, \"weightKg\": 10.25}]}"
                .formatted(today, ids.get("Squat"))).andExpect(status().isBadRequest());
        log("{\"date\": \"%s\", \"durationMinutes\": 30}".formatted(today.minusDays(7))).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("suggest: visit minutes, plan exercises matched with last sets; planDone ticks the plan; XP once a day")
    void suggestAndPlanDone() throws Exception {
        String owner = bearer(accessTokenFor(fx.gymA().owner()));
        String created = mockMvc.perform(post("/api/v1/manage/plan-templates").header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content(PLAN.formatted(unique("Push"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long template = ((Number) JsonPath.read(created, "$.data.id")).longValue();
        mockMvc.perform(post("/api/v1/manage/members/{id}/plans", member.getId()).header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content("{\"templateId\": %d, \"startDate\": \"%s\"}".formatted(template,
                        today.minusDays(3)))).andExpect(status().isCreated());
        Instant in = today.atStartOfDay(ZoneId.of(fx.gymA().gym().getTimezone())).plusHours(7).toInstant();
        attendanceRepository.save(Attendance.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .checkInAt(in).checkOutAt(in.plusSeconds(62 * 60)).build());
        log("""
                {"date": "%s", "durationMinutes": 40, "exercises": [{"exerciseId": %d, "sets": 3, "reps": 10, "weightKg": 50}]}"""
                .formatted(today.minusDays(2), ids.get("Bench press"))).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/me/workouts/suggest").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.date").value(today.toString()))
                .andExpect(jsonPath("$.data.alreadyLogged").value(nullValue()))
                .andExpect(jsonPath("$.data.durationMinutes").value(60))
                .andExpect(jsonPath("$.data.suggestedFrom").value("PLAN"))
                .andExpect(jsonPath("$.data.suggestedParts", containsInAnyOrder("CHEST", "LEGS")))
                .andExpect(jsonPath("$.data.planExercises", hasSize(3)))
                .andExpect(jsonPath("$.data.planExercises[1].exerciseId").value(ids.get("Squat")))
                .andExpect(jsonPath("$.data.planExercises[2].exerciseId").value(nullValue()))
                .andExpect(jsonPath("$.data.lastByExercise", hasSize(1)))
                .andExpect(jsonPath("$.data.lastByExercise[0].weightKg").value(50.0))
                .andExpect(jsonPath("$.data.lastByExercise[0].date").value(today.minusDays(2).toString()));
        mockMvc.perform(get("/api/v1/me/workouts/suggest").param("date", today.plusDays(1).toString()).header("Authorization", token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/me/game").header("Authorization", token)).andExpect(jsonPath("$.data.todayXp").value(50));
        long session = id(log("{\"date\": \"%s\", \"durationMinutes\": 60, \"bodyParts\": [\"CHEST\"], \"planDone\": true}".formatted(today))
                .andExpect(status().isCreated()));
        mockMvc.perform(get("/api/v1/me/plans").header("Authorization", token)).andExpect(jsonPath("$.data[0].doneToday").value(true));
        mockMvc.perform(get("/api/v1/me/game").header("Authorization", token)).andExpect(jsonPath("$.data.todayXp").value(90));
        mockMvc.perform(get("/api/v1/me/workouts/suggest").header("Authorization", token))
                .andExpect(jsonPath("$.data.alreadyLogged").value(session));
    }

    @Test
    @DisplayName("balance: too few sessions, then missed and focus; synced workouts left out; staff mirror and scope")
    void balance() throws Exception {
        log("{\"date\": \"%s\", \"durationMinutes\": 60, \"bodyParts\": [\"CHEST\", \"ARMS\"]}".formatted(today)).andExpect(status().isCreated());
        log("{\"date\": \"%s\", \"durationMinutes\": 45, \"bodyParts\": [\"BACK\"]}".formatted(today.minusDays(2))).andExpect(status().isCreated());
        WorkoutLog synced = workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), today).get(0);
        workoutRepository.save(WorkoutLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(today).workoutTypeId(synced.getWorkoutTypeId()).durationMinutes((short) 30).caloriesBurned(100)
                .source(LogSource.MOBILE_APP).bodyParts(new java.util.HashSet<>(List.of(BodyPart.LEGS))).build());

        mockMvc.perform(get("/api/v1/me/workouts/balance").param("days", "7").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessions").value(2))
                .andExpect(jsonPath("$.data.minSessionsMet").value(false))
                .andExpect(jsonPath("$.data.missed").value(nullValue()))
                .andExpect(jsonPath("$.data.lastLoggedDate").value(today.toString()))
                .andExpect(jsonPath("$.data.suggestionKey").value("workoutBalance.logMore"));

        log("{\"date\": \"%s\", \"durationMinutes\": 30, \"bodyParts\": [\"CARDIO\"]}".formatted(today.minusDays(3))).andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/me/workouts/balance").header("Authorization", token))
                .andExpect(jsonPath("$.data.days").value(30))
                .andExpect(jsonPath("$.data.minSessionsMet").value(true))
                .andExpect(jsonPath("$.data.minutes").value(135))
                .andExpect(jsonPath("$.data.missed", containsInAnyOrder("SHOULDERS", "LEGS", "CORE")))
                .andExpect(jsonPath("$.data.focus.reason").value("MISSED"))
                .andExpect(jsonPath("$.data.parts[0].bodyPart").value("CHEST"))
                .andExpect(jsonPath("$.data.parts[0].daysSince").value(0))
                .andExpect(jsonPath("$.data.parts[4].sessions").value(0));
        mockMvc.perform(get("/api/v1/me/workouts/balance").param("days", "14").header("Authorization", token))
                .andExpect(status().isBadRequest());

        String admin = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        mockMvc.perform(get("/api/v1/manage/members/{id}/workouts/balance", member.getId()).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.sessions").value(3));
        mockMvc.perform(get("/api/v1/manage/members/{id}/workouts/balance", member.getId())
                .header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin())))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/manage/members/{id}/workouts/balance", member.getId())
                .header("Authorization", bearer(accessTokenFor(fx.gymB().owner())))).andExpect(status().isNotFound());
    }
}
