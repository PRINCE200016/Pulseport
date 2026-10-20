package com.pulseport.platform;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M7.1: Phase 7 feature flags on subscription plans and the plan feature guard (D48). */
class PlanFeatureIntegrationTest extends IntegrationTestSupport {

    private static final String PLANS = "/api/v1/platform/subscription-plans";

    @Autowired private PlanFeatureGuard guard;

    private String admin;

    @BeforeEach
    void admin() throws Exception {
        admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
    }

    private static String planJson(String name, String featuresJson) {
        return """
                {"name": "%s", "billingCycle": "MONTHLY", "price": 999, "maxBranches": 1, "maxMembers": 100,
                 "aiBuddyEnabled": false, "aiDailyLimitPerMember": 0%s}""".formatted(name,
                featuresJson == null ? "" : ", \"features\": " + featuresJson);
    }

    @Test
    @DisplayName("a new plan without features includes all; a chosen set is saved in a fixed order; update without features keeps them")
    void featuresOnPlans() throws Exception {
        mockMvc.perform(post(PLANS).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(unique("All"), null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.features", hasSize(PlanFeature.values().length)));

        String name = unique("Basic");
        String body = mockMvc.perform(post(PLANS).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(name, "[\"CLASSES\", \"ENQUIRIES\", \"CLASSES\"]")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.features", contains("ENQUIRIES", "CLASSES")))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.data.id")).longValue();

        mockMvc.perform(put(PLANS + "/{id}", id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(name, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.features", contains("ENQUIRIES", "CLASSES")));
        mockMvc.perform(put(PLANS + "/{id}", id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(name, "[]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.features", hasSize(0)));

        mockMvc.perform(get("/api/v1/public/subscription-plans"))
                .andExpect(jsonPath("$.data[?(@.name == '%s')].features[0]".formatted(name)).doesNotExist());
    }

    @Test
    @DisplayName("an unknown feature code is a 400")
    void unknownFeature() throws Exception {
        mockMvc.perform(post(PLANS).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(unique("Bad"), "[\"TELEPORT\"]")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("the guard follows the gym's current plan; /auth/me lists the gym's features, null for the Platform Admin")
    void guardAndMe() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        var owner = createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null);

        // No subscription: nothing is included
        assertThat(guard.has(gym.getId(), PlanFeature.ENQUIRIES)).isFalse();

        subscribeGym(gym, PlanFeature.ENQUIRIES, PlanFeature.FREEZE);
        assertThat(guard.has(gym.getId(), PlanFeature.ENQUIRIES)).isTrue();
        assertThat(guard.has(gym.getId(), PlanFeature.CLASSES)).isFalse();
        assertThatThrownBy(() -> guard.require(gym.getId(), PlanFeature.CLASSES))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.FEATURE_NOT_IN_PLAN);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(accessTokenFor(owner))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.planFeatures", contains("ENQUIRIES", "FREEZE")));
        mockMvc.perform(get("/api/v1/owner/subscription").header("Authorization", bearer(accessTokenFor(owner))))
                .andExpect(jsonPath("$.data.plan.features", contains("ENQUIRIES", "FREEZE")));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", admin))
                .andExpect(jsonPath("$.data.planFeatures").doesNotExist());
    }
}
