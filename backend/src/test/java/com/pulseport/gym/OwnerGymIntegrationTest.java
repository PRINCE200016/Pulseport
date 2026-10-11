package com.pulseport.gym;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OwnerGymIntegrationTest extends IntegrationTestSupport {

    private static final String GYM = "/api/v1/owner/gym";

    @Autowired private AuditLogRepository auditLogRepository;

    private static final String VALID = """
            {"name": "Iron Temple", "ownerName": "Asha Kulkarni", "email": "Contact@IronTemple.example",
             "phone": "9876543210", "address": "12 MG Road", "city": "Pune", "state": "Maharashtra"}
            """;

    @Test
    @DisplayName("owner reads and updates their own gym; read-only fields stay unchanged")
    void readAndUpdate() throws Exception {
        TenantFixture fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        String token = accessTokenFor(fx.gymA().owner());

        mockMvc.perform(get(GYM).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(gym.getId()))
                .andExpect(jsonPath("$.data.name").value(gym.getName()))
                .andExpect(jsonPath("$.data.timezone").value("Asia/Kolkata"));

        mockMvc.perform(put(GYM).header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Iron Temple"))
                .andExpect(jsonPath("$.data.email").value("contact@irontemple.example"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        Gym saved = gymRepository.findById(gym.getId()).orElseThrow();
        assertThat(saved.getCity()).isEqualTo("Pune");
        assertThat(saved.getStatus()).isEqualTo(GymStatus.ACTIVE);
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", gym.getId()))
                .extracting(AuditLog::getAction).contains("GYM_PROFILE_UPDATED");
        // The other gym is untouched
        assertThat(gymRepository.findById(fx.gymB().gym().getId()).orElseThrow().getName())
                .isEqualTo(fx.gymB().gym().getName());
    }

    @Test
    @DisplayName("invalid profile is rejected with field errors")
    void validation() throws Exception {
        TenantFixture fx = createTenantFixture();
        mockMvc.perform(put(GYM).header("Authorization", bearer(accessTokenFor(fx.gymA().owner())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"ownerName\": \"A\", \"email\": \"bad\", \"phone\": \"123\", \"city\": \"Pune\", \"state\": \"MH\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'ownerName')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'phone')]").exists());
    }

    @Test
    @DisplayName("only the Gym Owner may use /owner/gym")
    void roleMatrix() throws Exception {
        TenantFixture fx = createTenantFixture();
        for (User user : List.of(fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0),
                createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            mockMvc.perform(get(GYM).header("Authorization", bearer(token))).andExpect(status().isForbidden());
            mockMvc.perform(put(GYM).header("Authorization", bearer(token))
                    .contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isForbidden());
        }
    }
}
