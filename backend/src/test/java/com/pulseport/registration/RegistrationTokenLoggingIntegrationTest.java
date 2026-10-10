package com.pulseport.registration;

import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The platform registration token is a secret (it is the QR link): it must never appear in logs. */
@ExtendWith(OutputCaptureExtension.class)
class RegistrationTokenLoggingIntegrationTest extends IntegrationTestSupport {

    @Test
    @DisplayName("registration, validation errors, duplicates, settings and QR downloads never log the token")
    void tokenNeverLogged(CapturedOutput output) throws Exception {
        String token = registrationToken();
        String link = "/api/v1/public/gym-registration/{token}";
        String email = unique("owner") + "@example.com";

        mockMvc.perform(get(link, token)).andExpect(status().isOk());
        registerGym(unique("Gym"), email).andExpect(status().isCreated());
        registerGym(unique("Gym"), email).andExpect(status().isConflict());
        mockMvc.perform(post(link, token).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(link, token).contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());

        String adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        mockMvc.perform(get("/api/v1/platform/settings").header("Authorization", adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/platform/settings/registration-qr").param("format", "pdf")
                .header("Authorization", adminToken)).andExpect(status().isOk());

        assertThat(output.getAll()).as("application output").isNotEmpty().doesNotContain(token);
    }
}
