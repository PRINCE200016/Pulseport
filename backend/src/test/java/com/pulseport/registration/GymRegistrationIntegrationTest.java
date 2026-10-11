package com.pulseport.registration;

import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GymRegistrationIntegrationTest extends IntegrationTestSupport {

    private static final String LINK = "/api/v1/public/gym-registration/{token}";

    @Test
    @DisplayName("GET with the platform token -> valid; any other token -> 404 NOT_FOUND")
    void validateLink() throws Exception {
        mockMvc.perform(get(LINK, registrationToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true));

        mockMvc.perform(get(LINK, "not-the-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("registration creates PENDING gym, INACTIVE first branch and PENDING owner; no codes yet")
    void registrationCreatesPendingRecords() throws Exception {
        String email = unique("owner") + "@example.com";

        registerGym("Iron Temple Pune", email.toUpperCase())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.gymName").value("Iron Temple Pune"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        User owner = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(owner.getEmail()).isEqualTo(email); // stored lower-case
        assertThat(owner.getRole()).isEqualTo(Role.GYM_OWNER);
        assertThat(owner.getStatus()).isEqualTo("PENDING");
        assertThat(owner.getBranchId()).isNull();
        assertThat(passwordEncoder.matches(PASSWORD, owner.getPasswordHash())).isTrue();

        Gym gym = gymRepository.findById(owner.getGymId()).orElseThrow();
        assertThat(gym.getStatus()).isEqualTo(GymStatus.PENDING);
        assertThat(gym.getGymCode()).isNull();
        assertThat(gym.getOwnerName()).isEqualTo("Asha Kulkarni");

        Branch branch = branchRepository.findByGymId(gym.getId()).get(0);
        assertThat(branch.getStatus()).isEqualTo(BranchStatus.INACTIVE);
        assertThat(branch.getBranchCode()).isNull();
        assertThat(branch.getMemberQrToken()).matches("[0-9a-f]{64}");

        // BR-03: the owner can log in only to see the pending state
        login(email, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING"));
    }

    @Test
    @DisplayName("POST with an invalid token -> 404 and nothing is created")
    void invalidTokenCreatesNothing() throws Exception {
        String email = unique("owner") + "@example.com";
        mockMvc.perform(post(LINK, "forwarded-or-guessed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(gymRegistrationJson("Fake Gym", email, "9876543210")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        assertThat(userRepository.findByEmailIgnoreCase(email)).isEmpty();
    }

    @Test
    @DisplayName("validation: phone, email, password and required sections -> 400 with field errors")
    void validation() throws Exception {
        mockMvc.perform(post(LINK, registrationToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"gym": {"name": "", "city": "Pune", "state": "MH"},
                                 "firstBranch": {"name": "Main", "city": "Pune", "phone": "12345"},
                                 "owner": {"fullName": "A", "email": "not-an-email", "phone": "5123456789", "password": "short"}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[*].field").value(org.hamcrest.Matchers.containsInAnyOrder(
                        "gym.name", "firstBranch.phone", "owner.fullName", "owner.email", "owner.phone", "owner.password")));

        mockMvc.perform(post(LINK, registrationToken()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field").value(org.hamcrest.Matchers.containsInAnyOrder(
                        "gym", "firstBranch", "owner")));
    }

    @Test
    @DisplayName("email already registered (any case) -> 409 DUPLICATE")
    void duplicateEmail() throws Exception {
        String email = unique("dup") + "@example.com";
        registerGym("First Gym", email).andExpect(status().isCreated());

        registerGym("Second Gym", email.toUpperCase())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("owner.email"));
    }

    @Test
    @DisplayName("6th registration from one IP within an hour -> 429 RATE_LIMITED (D7)")
    void registrationRateLimit() throws Exception {
        String ip = "192.0.2." + (System.nanoTime() % 250);
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post(LINK, registrationToken())
                            .header("X-Forwarded-For", ip)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(gymRegistrationJson("Gym " + i, unique("rl") + "@example.com", "9876543210")))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post(LINK, registrationToken())
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(gymRegistrationJson("Gym 6", unique("rl") + "@example.com", "9876543210")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));
    }

    @Test
    @DisplayName("public plans list shows active plans only")
    void publicPlans() throws Exception {
        SubscriptionPlan active = subscriptionPlanRepository.save(SubscriptionPlan.builder()
                .name(unique("Active plan")).billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).build());
        SubscriptionPlan inactive = subscriptionPlanRepository.save(SubscriptionPlan.builder()
                .name(unique("Retired plan")).billingCycle(BillingCycle.YEARLY).price(new BigDecimal("9999.00"))
                .isActive(false).build());

        mockMvc.perform(get("/api/v1/public/subscription-plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].name", hasItem(active.getName())))
                .andExpect(jsonPath("$.data[*].name", not(hasItem(inactive.getName()))));
    }
}
