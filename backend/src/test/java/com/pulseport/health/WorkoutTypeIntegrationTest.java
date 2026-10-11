package com.pulseport.health;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M3.1: the seeded workout types and their Platform Admin management. */
class WorkoutTypeIntegrationTest extends IntegrationTestSupport {

    private static final String TYPES = "/api/v1/platform/workout-types";

    @Test
    @DisplayName("the Appendix A types are seeded and the Platform Admin can add and edit types")
    void seedAndManage() throws Exception {
        String admin = accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null));
        String body = mockMvc.perform(get(TYPES).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> names = JsonPath.read(body, "$.data[*].name");
        assertThat(names).contains("Weight training (general)", "Skipping rope", "Other");
        assertThat((List<Double>) JsonPath.read(body, "$.data[?(@.name == 'Skipping rope')].metValue")).containsExactly(11.8);

        String name = unique("Kettlebell");
        String created = mockMvc.perform(post(TYPES).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s\", \"metValue\": 9.8}".formatted(name)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.active").value(true))
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(created, "$.data.id")).longValue();

        mockMvc.perform(post(TYPES).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s\", \"metValue\": 5}".formatted(name.toUpperCase())))
                .andExpect(status().isConflict());
        mockMvc.perform(put(TYPES + "/{id}", id).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s\", \"metValue\": 9.5, \"active\": false}".formatted(name)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.metValue").value(9.5))
                .andExpect(jsonPath("$.data.active").value(false));
        mockMvc.perform(post(TYPES).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"metValue\": 30.55}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'metValue')]").exists());
        mockMvc.perform(put(TYPES + "/{id}", Long.MAX_VALUE).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"X\", \"metValue\": 3}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("only the Platform Admin manages workout types")
    void roles() throws Exception {
        TenantFixture fx = createTenantFixture();
        for (User user : List.of(fx.gymA().owner(), fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0))) {
            String token = accessTokenFor(user);
            mockMvc.perform(get(TYPES).header("Authorization", bearer(token))).andExpect(status().isForbidden());
            mockMvc.perform(post(TYPES).header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\": \"Nope\", \"metValue\": 3}")).andExpect(status().isForbidden());
        }
    }
}
