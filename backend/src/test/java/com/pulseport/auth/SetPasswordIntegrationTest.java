package com.pulseport.auth;

import com.pulseport.gym.GymStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.2 set-password links: single use, 72-hour expiry, newest link only. */
class SetPasswordIntegrationTest extends IntegrationTestSupport {

    private static final String NEW_PASSWORD = "Fresh-Start-42";

    @Autowired private SetPasswordService setPasswordService;
    @Autowired private SetPasswordTokenRepository tokenRepository;

    private ResultActions setPassword(String token, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/set-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"%s\", \"password\": \"%s\"}".formatted(token, password)));
    }

    private User staffWithoutPassword() {
        var gym = createGym(GymStatus.ACTIVE);
        var branch = createBranch(gym);
        User user = createUser(Role.MEMBER, gym.getId(), branch.getId(), "ACTIVE", null);
        user.setMustChangePassword(true);
        return userRepository.save(user);
    }

    @Test
    @DisplayName("a link sets the password once, clears must-change-password and lets the user log in")
    void singleUse() throws Exception {
        User user = staffWithoutPassword();
        String token = setPasswordService.issue(user.getId());
        assertThat(token).matches("[0-9a-f]{64}");
        assertThat(tokenRepository.findAll()).noneMatch(t -> t.getTokenHash().equals(token));

        setPassword(token, NEW_PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        login(user.getEmail(), NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mustChangePassword").value(false));

        setPassword(token, "Another-Pass-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("token"));
        login(user.getEmail(), NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("an expired link is rejected")
    void expired() throws Exception {
        User user = staffWithoutPassword();
        String token = setPasswordService.issue(user.getId());
        tokenRepository.findAll().stream().filter(t -> t.getUserId().equals(user.getId())).forEach(t -> {
            t.setExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
            tokenRepository.save(t);
        });

        setPassword(token, NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("token"));
        login(user.getEmail(), NEW_PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("issuing a new link retires the older one; unknown tokens and weak passwords are rejected")
    void newestLinkOnly() throws Exception {
        User user = staffWithoutPassword();
        String first = setPasswordService.issue(user.getId());
        String second = setPasswordService.issue(user.getId());

        setPassword(first, NEW_PASSWORD).andExpect(status().isBadRequest());
        setPassword("f".repeat(64), NEW_PASSWORD).andExpect(status().isBadRequest());
        setPassword(second, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
        setPassword(second, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("the endpoint is public and ignores a stale bearer token")
    void publicEndpoint() throws Exception {
        User user = staffWithoutPassword();
        String token = setPasswordService.issue(user.getId());
        mockMvc.perform(post("/api/v1/auth/set-password").header("Authorization", "Bearer expired.or.garbage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"%s\", \"password\": \"%s\"}".formatted(token, NEW_PASSWORD)))
                .andExpect(status().isOk());
    }
}
