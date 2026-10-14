package com.pulseport.registration;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** W2: a gym registered with another gym's code records the referral; the Platform gym detail shows both sides. */
class GymReferralIntegrationTest extends IntegrationTestSupport {

    private Gym referrer;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        referrer = createGym(GymStatus.ACTIVE);
        referrer.setGymCode("GYM" + (1000 + Math.abs(UUID.randomUUID().hashCode() % 900000)));
        gymRepository.save(referrer);
        admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
    }

    private ResultActions register(String email, String referralCode) throws Exception {
        String body = gymRegistrationJson(unique("Gym"), email, "9876543210").trim();
        body = body.substring(0, body.length() - 1) + (referralCode == null ? "}" : ",\"referralCode\":\"" + referralCode + "\"}");
        return mockMvc.perform(post("/api/v1/public/gym-registration/{token}", registrationToken())
                .header("X-Forwarded-For", "198.51.100." + UUID.randomUUID().hashCode())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Gym registered(String email) {
        return gymRepository.findAll().stream().filter(g -> email.equals(g.getEmail())).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("a registration with a gym code (any case) records the referrer; the detail shows it and the referrer's count")
    void referralRecorded() throws Exception {
        String email = unique("owner") + "@example.com";
        register(email, referrer.getGymCode().toLowerCase()).andExpect(status().isCreated());
        Gym gym = registered(email);
        assertThat(gym.getReferredByGymId()).isEqualTo(referrer.getId());

        mockMvc.perform(get("/api/v1/platform/gyms/{id}", gym.getId()).header("Authorization", admin))
                .andExpect(jsonPath("$.data.referredBy.gymCode").value(referrer.getGymCode()))
                .andExpect(jsonPath("$.data.referredBy.name").value(referrer.getName()));
        mockMvc.perform(get("/api/v1/platform/gyms/{id}", referrer.getId()).header("Authorization", admin))
                .andExpect(jsonPath("$.data.referralsMade").value(1))
                .andExpect(jsonPath("$.data.referredBy").doesNotExist());
    }

    @Test
    @DisplayName("no code is fine; an unknown, malformed or deleted gym's code is a field error and nothing is created")
    void invalidCodes() throws Exception {
        String plain = unique("owner") + "@example.com";
        register(plain, null).andExpect(status().isCreated());
        assertThat(registered(plain).getReferredByGymId()).isNull();
        register(unique("owner") + "@example.com", "").andExpect(status().isCreated());

        Gym deleted = createGym(GymStatus.DELETED);
        deleted.setGymCode("GYM" + (1000 + Math.abs(UUID.randomUUID().hashCode() % 900000)));
        gymRepository.save(deleted);
        for (String code : new String[] {"GYM9999999", "not a code", deleted.getGymCode()}) {
            String email = unique("owner") + "@example.com";
            register(email, code)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("referralCode"));
            assertThat(gymRepository.findAll()).noneMatch(g -> email.equals(g.getEmail()));
        }
    }

    @Test
    @DisplayName("the Platform Admin can record the referral when adding a gym")
    void adminAddsWithReferral() throws Exception {
        String email = unique("owner") + "@example.com";
        mockMvc.perform(post("/api/v1/platform/gyms").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"gym":{"name":"%s","city":"Pune","state":"Maharashtra"},
                                 "firstBranch":{"name":"Main","city":"Pune"},
                                 "owner":{"fullName":"Asha Kulkarni","email":"%s","phone":"9876543210"},
                                 "referralCode":"%s"}
                                """.formatted(unique("Gym"), email, referrer.getGymCode())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.referredBy.id").value(referrer.getId()));
    }
}
