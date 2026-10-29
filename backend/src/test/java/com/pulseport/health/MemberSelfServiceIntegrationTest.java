package com.pulseport.health;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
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
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M3.2: the member's own health logging, calories, window, consent, progress, profile and Home. */
class MemberSelfServiceIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Autowired private WorkoutTypeRepository workoutTypeRepository;
    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;

    private TenantFixture fx;
    private User member;
    private String token;
    private Long weightTraining; // MET 5.0

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        member = fx.gymA().branch1().members().get(0);
        token = accessTokenFor(member);
        weightTraining = workoutTypeRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(t -> t.getName().equals("Weight training (general)")).findFirst().orElseThrow().getId();
    }

    private ResultActions consent(String t) throws Exception {
        return mockMvc.perform(put("/api/v1/me/settings").header("Authorization", bearer(t))
                .contentType(MediaType.APPLICATION_JSON).content("{\"healthDataConsent\": true}"));
    }

    private ResultActions saveDay(String t, LocalDate date, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/me/logs/daily/{date}", date).header("Authorization", bearer(t))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions addWorkout(String t, LocalDate date, long typeId, int minutes) throws Exception {
        return mockMvc.perform(post("/api/v1/me/workouts").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"%s\", \"workoutTypeId\": %d, \"durationMinutes\": %d}".formatted(date, typeId, minutes)));
    }

    private ResultActions saveWeight(String t, LocalDate date, String kg) throws Exception {
        return mockMvc.perform(post("/api/v1/me/weights").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"%s\", \"weightKg\": %s}".formatted(date, kg)));
    }

    @Test
    @DisplayName("logging needs health-data consent (D17); giving consent records the time")
    void consentRequired() throws Exception {
        saveDay(token, TODAY, "{\"steps\": 5000}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("CONSENT_REQUIRED"));
        addWorkout(token, TODAY, weightTraining, 30).andExpect(status().isUnprocessableEntity());
        saveWeight(token, TODAY, "70.5").andExpect(status().isUnprocessableEntity());

        consent(token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.healthDataConsent").value(true))
                .andExpect(jsonPath("$.data.consentAt", notNullValue()));
        saveDay(token, TODAY, "{\"steps\": 5000}").andExpect(status().isOk());
    }

    @Test
    @DisplayName("calories follow spec 8.4: 70 kg default, stored workout calories, step calories recalculated on weight change")
    void calories() throws Exception {
        consent(token);
        saveDay(token, TODAY, "{\"steps\": 10000, \"waterGlasses\": 6, \"sleepMinutes\": 420}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stepCalories").value(400))
                .andExpect(jsonPath("$.data.totalCaloriesBurned").value(400))
                .andExpect(jsonPath("$.data.weightKgUsed").value(70));
        addWorkout(token, TODAY, weightTraining, 60)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.caloriesBurned").value(350))
                .andExpect(jsonPath("$.data.workoutTypeName").value("Weight training (general)"));
        mockMvc.perform(get("/api/v1/me/logs/daily").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.date").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.totalCaloriesBurned").value(750))
                .andExpect(jsonPath("$.data.workouts", hasSize(1)))
                .andExpect(jsonPath("$.data.editable").value(true));

        // A weight logged two days ago applies to today: steps 10000 at 85 kg = 486; the saved workout keeps 350
        saveWeight(token, TODAY.minusDays(2), "85.0").andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me/logs/daily").param("date", TODAY.toString()).header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.stepCalories").value(486))
                .andExpect(jsonPath("$.data.workoutCalories").value(350))
                .andExpect(jsonPath("$.data.totalCaloriesBurned").value(836));
        addWorkout(token, TODAY, weightTraining, 60).andExpect(jsonPath("$.data.caloriesBurned").value(425));

        // A workout on a day without a daily log creates the day with its total
        addWorkout(token, TODAY.minusDays(1), weightTraining, 30).andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/me/logs/daily").param("date", TODAY.minusDays(1).toString()).header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.totalCaloriesBurned").value(213))
                .andExpect(jsonPath("$.data.steps").doesNotExist());
    }

    @Test
    @DisplayName("only the last 7 days can be changed (D18); future days are refused")
    void editWindow() throws Exception {
        consent(token);
        saveDay(token, TODAY.minusDays(6), "{\"steps\": 100}").andExpect(status().isOk());
        saveDay(token, TODAY.minusDays(7), "{\"steps\": 100}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("date"));
        saveDay(token, TODAY.plusDays(1), "{\"steps\": 100}").andExpect(status().isBadRequest());
        addWorkout(token, TODAY.minusDays(8), weightTraining, 30).andExpect(status().isBadRequest());
        saveWeight(token, TODAY.minusDays(10), "70").andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/me/logs/daily").param("date", TODAY.minusDays(30).toString()).header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.editable").value(false));
    }

    @Test
    @DisplayName("sleep from start and end, value ranges, and clearing values")
    void sleepAndRanges() throws Exception {
        consent(token);
        saveDay(token, TODAY, "{\"sleepStart\": \"%sT23:00:00+05:30\", \"sleepEnd\": \"%sT06:30:00+05:30\"}"
                        .formatted(TODAY.minusDays(1), TODAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sleepMinutes").value(450))
                .andExpect(jsonPath("$.data.sleepStart", notNullValue()));
        saveDay(token, TODAY, "{\"sleepEnd\": \"%sT06:30:00+05:30\"}".formatted(TODAY)).andExpect(status().isBadRequest());
        saveDay(token, TODAY, "{\"sleepStart\": \"%sT07:00:00+05:30\", \"sleepEnd\": \"%sT06:00:00+05:30\"}".formatted(TODAY, TODAY))
                .andExpect(status().isBadRequest());
        saveDay(token, TODAY, "{\"steps\": 100001, \"waterGlasses\": 31, \"sleepMinutes\": 1441}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors", hasSize(3)));
        saveDay(token, TODAY, "{\"steps\": 1200}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sleepMinutes").doesNotExist())
                .andExpect(jsonPath("$.data.steps").value(1200));
    }

    @Test
    @DisplayName("D88: mood 1-5 is saved and returned; out of range is refused; omitting it clears it like the other values")
    void mood() throws Exception {
        consent(token);
        saveDay(token, TODAY, "{\"steps\": 4000, \"mood\": 4}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mood").value(4))
                .andExpect(jsonPath("$.data.steps").value(4000));
        mockMvc.perform(get("/api/v1/me/logs/daily").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.mood").value(4));
        saveDay(token, TODAY, "{\"mood\": 6}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("mood"));
        saveDay(token, TODAY, "{\"mood\": 0}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("mood"));
        mockMvc.perform(get("/api/v1/me/logs/daily").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.mood").value(4));
        // A client without mood (older app) keeps working; the day is replaced, so mood is cleared like steps would be
        saveDay(token, TODAY, "{\"steps\": 5000}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.steps").value(5000))
                .andExpect(jsonPath("$.data.mood").doesNotExist());
        // Another member does not see it
        mockMvc.perform(get("/api/v1/me/logs/daily").header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().members().get(1)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.mood").doesNotExist());
    }

    @Test
    @DisplayName("workouts: update and delete recalculate; another member's workout is 404; inactive types are refused")
    void workouts() throws Exception {
        consent(token);
        String body = addWorkout(token, TODAY, weightTraining, 60).andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        mockMvc.perform(put("/api/v1/me/workouts/{id}", id).header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workoutTypeId\": %d, \"durationMinutes\": 30}".formatted(weightTraining)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.caloriesBurned").value(175));

        String other = accessTokenFor(fx.gymA().branch1().members().get(1));
        mockMvc.perform(put("/api/v1/me/workouts/{id}", id).header("Authorization", bearer(other)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workoutTypeId\": %d, \"durationMinutes\": 1}".formatted(weightTraining)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/me/workouts/{id}", id).header("Authorization", bearer(other))).andExpect(status().isNotFound());

        WorkoutType retired = workoutTypeRepository.save(WorkoutType.builder().name(unique("Retired")).metValue(new BigDecimal("3.0"))
                .active(false).build());
        addWorkout(token, TODAY, retired.getId(), 30)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("workoutTypeId"));
        mockMvc.perform(get("/api/v1/me/workout-types").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data[?(@.id == %d)]".formatted(retired.getId())).isEmpty());

        mockMvc.perform(delete("/api/v1/me/workouts/{id}", id).header("Authorization", bearer(token))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me/logs/daily").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.workouts", hasSize(0)))
                .andExpect(jsonPath("$.data.totalCaloriesBurned").value(0));
    }

    @Test
    @DisplayName("progress: one point per day, averages over logged days, goal days and weights")
    void progress() throws Exception {
        consent(token);
        mockMvc.perform(put("/api/v1/me/goals").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stepGoal\": 8000, \"sleepGoalMinutes\": 420, \"waterGoal\": 8}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.stepGoal").value(8000));
        saveDay(token, TODAY, "{\"steps\": 9000, \"sleepMinutes\": 480, \"waterGlasses\": 8}");
        saveDay(token, TODAY.minusDays(2), "{\"steps\": 5000, \"sleepMinutes\": 360, \"waterGlasses\": 4}");
        saveWeight(token, TODAY.minusDays(3), "72.5");

        mockMvc.perform(get("/api/v1/me/progress").param("range", "week").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days", hasSize(7)))
                .andExpect(jsonPath("$.data.to").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.averages.loggedDays").value(2))
                .andExpect(jsonPath("$.data.averages.steps").value(7000))
                .andExpect(jsonPath("$.data.averages.sleepMinutes").value(420))
                .andExpect(jsonPath("$.data.goalDays.steps").value(1))
                .andExpect(jsonPath("$.data.goalDays.sleep").value(1))
                .andExpect(jsonPath("$.data.goalDays.water").value(1))
                .andExpect(jsonPath("$.data.weights[0].weightKg").value(72.5));
        mockMvc.perform(get("/api/v1/me/progress").param("range", "3months").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.days", hasSize(90)));
        mockMvc.perform(get("/api/v1/me/progress").param("range", "year").header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/me/goals").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stepGoal\": 10, \"sleepGoalMinutes\": 9999, \"waterGoal\": 0}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors", hasSize(3)));
    }

    @Test
    @DisplayName("profile, settings, membership and Home")
    void profileSettingsHome() throws Exception {
        mockMvc.perform(put("/api/v1/me/profile").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Rahul Sharma\", \"phone\": \"9876543210\", \"gender\": \"MALE\", "
                                + "\"heightCm\": 175.5, \"fitnessGoal\": \"MUSCLE_GAIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Rahul Sharma"))
                .andExpect(jsonPath("$.data.heightCm").value(175.5))
                .andExpect(jsonPath("$.data.gymName").value(fx.gymA().gym().getName()));
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"uiLanguage\": \"hi\", \"buddyLanguage\": \"HINDI\", \"buddyName\": \"Sakha\", \"aiConsent\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uiLanguage").value("hi"))
                .andExpect(jsonPath("$.data.buddyName").value("Sakha"))
                .andExpect(jsonPath("$.data.aiBuddyEnabled").value(true))
                .andExpect(jsonPath("$.data.healthDataConsent").value(false));
        mockMvc.perform(put("/api/v1/me/settings").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"uiLanguage\": \"fr\"}"))
                .andExpect(status().isBadRequest());

        MembershipPlan plan = membershipPlanRepository.save(MembershipPlan.builder().gymId(member.getGymId())
                .accessType(AccessType.ALL_BRANCHES).name(unique("Monthly")).durationDays(30).price(BigDecimal.TEN)
                .benefits(new ArrayList<>(List.of("Locker"))).build());
        memberMembershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(TODAY.minusDays(27)).endDate(TODAY.plusDays(2))
                .status(MembershipStatus.ACTIVE).build());
        mockMvc.perform(get("/api/v1/me/membership").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.data.state").value("EXPIRING"))
                .andExpect(jsonPath("$.data.daysLeft").value(2))
                .andExpect(jsonPath("$.data.history", hasSize(1)))
                .andExpect(jsonPath("$.data.planBenefits[0]").value("Locker"));
        mockMvc.perform(get("/api/v1/me/home").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.date").value(TODAY.toString()))
                .andExpect(jsonPath("$.data.today.logged").value(false))
                .andExpect(jsonPath("$.data.goals.stepGoal").value(8000))
                .andExpect(jsonPath("$.data.healthDataConsent").value(false))
                .andExpect(jsonPath("$.data.membership.alert").value(true))
                .andExpect(jsonPath("$.data.membership.planName").value(plan.getName()))
                .andExpect(jsonPath("$.data.unreadNotifications").value(0))
                .andExpect(jsonPath("$.data.streak").value(0));
    }

    @Test
    @DisplayName("only members use /me")
    void roles() throws Exception {
        for (User user : List.of(fx.gymA().owner(), fx.gymA().branch1().admin(), createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String t = accessTokenFor(user);
            mockMvc.perform(get("/api/v1/me/home").header("Authorization", bearer(t))).andExpect(status().isForbidden());
            saveDay(t, TODAY, "{\"steps\": 1}").andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/v1/me/home")).andExpect(status().isUnauthorized());
    }
}
