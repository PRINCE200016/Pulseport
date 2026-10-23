package com.pulseport.training;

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
import java.time.YearMonth;
import java.time.ZoneId;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.5 personal training: trainers, packages, sale, sessions, summary, member view, scope and feature. */
class PtIntegrationTest extends IntegrationTestSupport {

    private TenantFixture fx;
    private String owner;
    private String admin1;
    private User member;
    private LocalDate today;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.PERSONAL_TRAINING);
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        admin1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        member = fx.gymA().branch1().members().get(0);
        today = LocalDate.now(ZoneId.of(fx.gymA().gym().getTimezone()));
    }

    private long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    private ResultActions json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String token, String body)
            throws Exception {
        return mockMvc.perform(req.header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    @DisplayName("sell a 3-session package with a trainer, log every session, then it completes; summary shows sessions and commission")
    void sellAndUse() throws Exception {
        long trainer = id(json(post("/api/v1/manage/trainers"), admin1,
                "{\"name\": \"Vikram Rao\", \"phone\": \"9876501234\", \"speciality\": \"Strength\", \"commissionPercent\": 20}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch1().branch().getId())));
        long pkg = id(json(post("/api/v1/owner/pt-packages"), owner,
                "{\"name\": \"3 sessions\", \"sessions\": 3, \"validityDays\": 30, \"price\": 3000}").andExpect(status().isCreated()));
        // Branch admins read packages but cannot create them
        json(post("/api/v1/owner/pt-packages"), admin1, "{\"name\": \"x\", \"sessions\": 1, \"validityDays\": 1, \"price\": 1}")
                .andExpect(status().isForbidden());

        long sold = id(json(post("/api/v1/manage/members/{id}/pt-packages", member.getId()), admin1,
                "{\"packageId\": %d, \"trainerId\": %d}".formatted(pkg, trainer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sessionsLeft").value(3))
                .andExpect(jsonPath("$.data.amount").value(3000.0))
                .andExpect(jsonPath("$.data.trainerName").value("Vikram Rao"))
                .andExpect(jsonPath("$.data.endDate").value(today.plusDays(29).toString())));

        for (int i = 0; i < 3; i++) {
            json(post("/api/v1/manage/member-pt-packages/{id}/sessions", sold), admin1, "{}").andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/v1/manage/members/{id}/pt-packages", member.getId()).header("Authorization", owner))
                .andExpect(jsonPath("$.data[0].sessionsLeft").value(0))
                .andExpect(jsonPath("$.data[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data[0].lastSession").value(today.toString()));
        json(post("/api/v1/manage/member-pt-packages/{id}/sessions", sold), admin1, "{}").andExpect(status().isUnprocessableEntity());

        mockMvc.perform(get("/api/v1/manage/trainers/summary").param("month", YearMonth.from(today).toString()).header("Authorization", owner))
                .andExpect(jsonPath("$.data.trainers", hasSize(1)))
                .andExpect(jsonPath("$.data.trainers[0].sessions").value(3))
                .andExpect(jsonPath("$.data.trainers[0].packagesSold").value(1))
                .andExpect(jsonPath("$.data.trainers[0].commission").value(600.0))
                .andExpect(jsonPath("$.data.totalSales").value(3000.0));

        mockMvc.perform(get("/api/v1/me/pt-packages").header("Authorization", bearer(accessTokenFor(member))))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].sessionsUsed").value(3));
    }

    @Test
    @DisplayName("rules: session dates, inactive package and trainer, amount override, future session refused")
    void rules() throws Exception {
        long pkg = id(json(post("/api/v1/owner/pt-packages"), owner, "{\"name\": \"10 sessions\", \"sessions\": 10, \"validityDays\": 60, \"price\": 8000}"));
        long sold = id(json(post("/api/v1/manage/members/{id}/pt-packages", member.getId()), owner,
                "{\"packageId\": %d, \"amount\": 7000}".formatted(pkg)).andExpect(jsonPath("$.data.amount").value(7000.0)));
        json(post("/api/v1/manage/member-pt-packages/{id}/sessions", sold), owner, "{\"date\": \"%s\"}".formatted(today.plusDays(1)))
                .andExpect(status().isBadRequest());
        json(post("/api/v1/manage/member-pt-packages/{id}/sessions", sold), owner, "{\"date\": \"%s\"}".formatted(today.minusDays(1)))
                .andExpect(status().isBadRequest());

        json(put("/api/v1/owner/pt-packages/{id}", pkg), owner,
                "{\"name\": \"10 sessions\", \"sessions\": 10, \"validityDays\": 60, \"price\": 8000, \"active\": false}")
                .andExpect(jsonPath("$.data.active").value(false));
        json(post("/api/v1/manage/members/{id}/pt-packages", member.getId()), owner, "{\"packageId\": %d}".formatted(pkg))
                .andExpect(status().isBadRequest());

        long trainer = id(json(post("/api/v1/manage/trainers"), owner, "{\"branchId\": %d, \"name\": \"Neha\", \"commissionPercent\": 10, \"active\": false}"
                .formatted(fx.gymA().branch1().branch().getId())));
        json(post("/api/v1/manage/member-pt-packages/{id}/sessions", sold), owner, "{\"trainerId\": %d}".formatted(trainer))
                .andExpect(status().isBadRequest());
        json(post("/api/v1/manage/trainers"), owner, "{\"name\": \"No branch\", \"commissionPercent\": 10}").andExpect(status().isBadRequest());
        json(post("/api/v1/manage/trainers"), owner, "{\"branchId\": %d, \"name\": \"Too much\", \"commissionPercent\": 120}"
                .formatted(fx.gymA().branch1().branch().getId())).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("scope: a Branch Admin sees own-branch trainers and members only; other gyms are 404; feature off is 403")
    void scopeAndFeature() throws Exception {
        long t2 = id(json(post("/api/v1/manage/trainers"), owner, "{\"branchId\": %d, \"name\": \"Branch two\", \"commissionPercent\": 5}"
                .formatted(fx.gymA().branch2().branch().getId())));
        mockMvc.perform(get("/api/v1/manage/trainers").header("Authorization", admin1)).andExpect(jsonPath("$.data", hasSize(0)));
        json(put("/api/v1/manage/trainers/{id}", t2), admin1, "{\"name\": \"x\", \"commissionPercent\": 5}").andExpect(status().isNotFound());
        User otherBranchMember = fx.gymA().branch2().members().get(0);
        mockMvc.perform(get("/api/v1/manage/members/{id}/pt-packages", otherBranchMember.getId()).header("Authorization", admin1))
                .andExpect(status().isNotFound());
        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        mockMvc.perform(get("/api/v1/manage/members/{id}/pt-packages", member.getId()).header("Authorization", ownerB))
                .andExpect(status().isNotFound());

        subscribeGym(fx.gymA().gym(), PlanFeature.FREEZE);
        mockMvc.perform(get("/api/v1/manage/trainers").header("Authorization", owner))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("FEATURE_NOT_IN_PLAN"));
        mockMvc.perform(get("/api/v1/me/pt-packages").header("Authorization", bearer(accessTokenFor(member))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
    }
}
