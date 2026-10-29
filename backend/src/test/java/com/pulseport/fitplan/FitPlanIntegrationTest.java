package com.pulseport.fitplan;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.platform.PlanFeature;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.7 workout and diet plans: templates, assignment with replacement, today's day, scope and feature. */
class FitPlanIntegrationTest extends IntegrationTestSupport {

    private static final String WORKOUT = """
            {"kind": "WORKOUT", "name": "%s", "description": "3-day split", "workout": {"days": [
              {"name": "Push", "exercises": [{"name": "Bench press", "sets": 4, "reps": "8-10", "restSeconds": 90}]},
              {"name": "Pull", "exercises": [{"name": "Rows", "sets": 3, "reps": "12"}]},
              {"name": "Legs", "exercises": [{"name": "Squat", "sets": 5, "reps": "5", "note": "Warm up first"}]}]}}""";
    private static final String DIET = """
            {"kind": "DIET", "name": "%s", "diet": {"meals": [
              {"name": "Breakfast", "time": "08:00", "items": ["Oats", "2 eggs"]},
              {"name": "Dinner", "items": ["Dal", "Rice"]}]}}""";

    private TenantFixture fx;
    private String owner;
    private LocalDate today;
    private User a;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.WORKOUT_PLANS);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
        a = fx.gymA().branch1().members().get(0);
    }

    private ResultActions create(String token, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/manage/plan-templates").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    private ResultActions assign(String token, User member, long templateId, LocalDate start) throws Exception {
        String startJson = start == null ? "" : ", \"startDate\": \"%s\"".formatted(start);
        return mockMvc.perform(post("/api/v1/manage/members/{id}/plans", member.getId()).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"templateId\": %d%s}".formatted(templateId, startJson)));
    }

    @Test
    @DisplayName("D78: the member ticks today's workout once, can undo it the same day; staff see 7/30-day completion")
    void workoutDone() throws Exception {
        String member = bearer(accessTokenFor(a));
        mockMvc.perform(put("/api/v1/me/plans/workout/done").header("Authorization", member))
                .andExpect(status().isUnprocessableEntity());
        long w = id(create(owner, WORKOUT.formatted("Tick")));
        assign(owner, a, w, today.minusDays(9)).andExpect(status().isCreated());
        // D85: the member is told (in-app, and pushed when push is configured)
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", member))
                .andExpect(jsonPath("$.data.items[0].type").value("PLAN_ASSIGNED"))
                .andExpect(jsonPath("$.data.items[0].title").value("New workout plan"));

        mockMvc.perform(put("/api/v1/me/plans/workout/done").header("Authorization", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.date").value(today.toString()))
                .andExpect(jsonPath("$.data.dayIndex").value(0));
        mockMvc.perform(put("/api/v1/me/plans/workout/done").header("Authorization", member)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me/plans").header("Authorization", member))
                .andExpect(jsonPath("$.data[0].doneToday").value(true));
        mockMvc.perform(get("/api/v1/manage/members/{id}/plans/workout/completion", a.getId()).header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasPlan").value(true))
                .andExpect(jsonPath("$.data.done7").value(1))
                .andExpect(jsonPath("$.data.planned7").value(7))
                .andExpect(jsonPath("$.data.planned30").value(10))
                .andExpect(jsonPath("$.data.doneDates[0]").value(today.toString()));
        mockMvc.perform(get("/api/v1/manage/members/{id}/plans/workout/completion", a.getId())
                .header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin())))).andExpect(status().isNotFound());
        // D89: the member sees the same numbers for their own plan
        mockMvc.perform(get("/api/v1/me/plans/workout/completion").header("Authorization", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasPlan").value(true))
                .andExpect(jsonPath("$.data.done7").value(1))
                .andExpect(jsonPath("$.data.planned7").value(7))
                .andExpect(jsonPath("$.data.done30").value(1))
                .andExpect(jsonPath("$.data.planned30").value(10))
                .andExpect(jsonPath("$.data.doneDates", hasSize(1)))
                .andExpect(jsonPath("$.data.doneDates[0]").value(today.toString()));
        // D87: the tick is worth 40 XP today; strength = 1 ticked of 10 planned days
        mockMvc.perform(get("/api/v1/me/game").header("Authorization", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.todayXp").value(40))
                .andExpect(jsonPath("$.data.stats.strength").value(10));
        // Another member has no plan; staff cannot use the member endpoint
        mockMvc.perform(get("/api/v1/me/plans/workout/completion")
                        .header("Authorization", bearer(accessTokenFor(fx.gymA().branch1().members().get(1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasPlan").value(false))
                .andExpect(jsonPath("$.data.done30").value(0))
                .andExpect(jsonPath("$.data.doneDates", hasSize(0)));
        mockMvc.perform(get("/api/v1/me/plans/workout/completion").header("Authorization", owner)).andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/me/plans/workout/done").header("Authorization", member)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me/plans").header("Authorization", member))
                .andExpect(jsonPath("$.data[0].doneToday").value(false));
    }

    @Test
    @DisplayName("assigning copies the template, replaces the plan of the same kind, and shows today's rotating day to the member")
    void assignAndRead() throws Exception {
        long w1 = id(create(owner, WORKOUT.formatted("Beginner")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.workout.days", hasSize(3))));
        long w2 = id(create(owner, WORKOUT.formatted("Advanced")));
        long d = id(create(owner, DIET.formatted("Veg 1800")).andExpect(jsonPath("$.data.diet.meals[0].items", hasSize(2))));

        assign(owner, a, w1, today.minusDays(4)).andExpect(status().isCreated()).andExpect(jsonPath("$.data.todayDay").value(1));
        assign(bearer(accessTokenFor(fx.gymA().branch1().admin())), a, w2, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.todayDay").value(0));
        assign(owner, a, d, null).andExpect(status().isCreated());

        // Editing the template does not change the member's copy
        mockMvc.perform(put("/api/v1/manage/plan-templates/{id}", w2).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(WORKOUT.formatted("Advanced v2")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("Advanced v2"));

        mockMvc.perform(get("/api/v1/me/plans").header("Authorization", bearer(accessTokenFor(a))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].kind").value("DIET"))
                .andExpect(jsonPath("$.data[1].name").value("Advanced"))
                .andExpect(jsonPath("$.data[1].workout.days[2].exercises[0].note").value("Warm up first"));

        mockMvc.perform(delete("/api/v1/manage/members/{id}/plans/DIET", a.getId()).header("Authorization", owner))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/manage/members/{id}/plans", a.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[*].kind", hasItem("WORKOUT")));
    }

    @Test
    @DisplayName("validation: content must match the kind, kind cannot change, inactive templates cannot be assigned")
    void validation() throws Exception {
        create(owner, "{\"kind\": \"WORKOUT\", \"name\": \"Empty\"}").andExpect(status().isBadRequest());
        create(owner, "{\"kind\": \"WORKOUT\", \"name\": \"No days\", \"workout\": {\"days\": []}}").andExpect(status().isBadRequest());
        long w = id(create(owner, WORKOUT.formatted("Base")));
        mockMvc.perform(put("/api/v1/manage/plan-templates/{id}", w).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(DIET.formatted("Base")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/manage/plan-templates/{id}", w).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(WORKOUT.formatted("Base").replace("{\"kind\"", "{\"active\": false, \"kind\"")))
                .andExpect(jsonPath("$.data.active").value(false));
        assign(owner, a, w, null).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("scope: other branch admins and other gyms get 404; members without the feature see nothing; staff get 403")
    void scopeAndFeature() throws Exception {
        long w = id(create(owner, WORKOUT.formatted("Scoped")));
        assign(bearer(accessTokenFor(fx.gymA().branch2().admin())), a, w, null).andExpect(status().isNotFound());
        subscribeGym(fx.gymB().gym(), PlanFeature.WORKOUT_PLANS);
        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        assign(ownerB, fx.gymB().branch1().members().get(0), w, null).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/manage/plan-templates").header("Authorization", ownerB))
                .andExpect(jsonPath("$.data", hasSize(0)));

        assign(owner, a, w, null).andExpect(status().isCreated());
        subscribeGym(fx.gymA().gym(), PlanFeature.CLASSES);
        mockMvc.perform(get("/api/v1/me/plans").header("Authorization", bearer(accessTokenFor(a))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
        // D89: without the feature the member's completion is empty, not an error
        mockMvc.perform(get("/api/v1/me/plans/workout/completion").header("Authorization", bearer(accessTokenFor(a))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasPlan").value(false))
                .andExpect(jsonPath("$.data.planned30").value(0));
        mockMvc.perform(get("/api/v1/manage/plan-templates").header("Authorization", owner))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
    }
}
