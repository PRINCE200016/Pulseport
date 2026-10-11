package com.pulseport.security;

import com.pulseport.auth.User;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D24 limits through the real security chain, with the production default values. */
class RateLimitAndOverloadIntegrationTest extends IntegrationTestSupport {

    private static final int PER_USER = 120;
    private static final int PER_IP = 60;

    private static String randomIp() {
        int n = UUID.randomUUID().hashCode() & 0xFFFF;
        return "198.18." + (n >> 8) + "." + (n & 0xFF);
    }

    @Test
    void signedInUserIsLimitedPerUser() throws Exception {
        User first = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        User second = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        String firstToken = accessTokenFor(first);
        String secondToken = accessTokenFor(second);

        for (int i = 0; i < PER_USER; i++) {
            mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(firstToken)))
                    .andExpect(status().isOk());
        }
        // The budget refills gradually (2 per second), so a few more may pass while the loop runs
        int code = 200;
        for (int i = 0; i < 40 && code == 200; i++) {
            code = mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(firstToken)))
                    .andReturn().getResponse().getStatus();
        }
        assertThat(code).isEqualTo(429);
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(firstToken)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(secondToken)))
                .andExpect(status().isOk());
    }

    @Test
    void anonymousCallerIsLimitedPerClientIp() throws Exception {
        String ip = randomIp();
        for (int i = 0; i < PER_IP; i++) {
            mockMvc.perform(get("/api/v1/public/subscription-plans").header("X-Forwarded-For", ip))
                    .andExpect(status().isOk());
        }
        // Drain whatever refilled while the loop ran (1 per second)
        int code = 200;
        for (int i = 0; i < 20 && code == 200; i++) {
            code = mockMvc.perform(get("/api/v1/public/subscription-plans").header("X-Forwarded-For", ip))
                    .andReturn().getResponse().getStatus();
        }
        assertThat(code).isEqualTo(429);
        // Forging an extra left-most entry does not escape the limit
        mockMvc.perform(get("/api/v1/public/subscription-plans").header("X-Forwarded-For", "6.6.6.6, " + ip))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));

        mockMvc.perform(get("/api/v1/public/subscription-plans").header("X-Forwarded-For", randomIp()))
                .andExpect(status().isOk());
    }

    @Test
    void healthPingIsNeverLimited() throws Exception {
        String ip = randomIp();
        for (int i = 0; i < PER_IP + 10; i++) {
            mockMvc.perform(get("/api/v1/health").header("X-Forwarded-For", ip)).andExpect(status().isOk());
        }
    }

    @Test
    void loginPerIpLimitCannotBeBypassedWithAForgedHeader() throws Exception {
        String ip = randomIp();
        // 30 per IP per 15 minutes (D7); every attempt uses a different account and a new forged entry
        for (int i = 0; i < 30; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", randomIp() + ", " + ip)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"identifier\":\"%s@example.com\",\"password\":\"wrong-password\"}".formatted(unique("nobody"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", randomIp() + ", " + ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"%s@example.com\",\"password\":\"wrong-password\"}".formatted(unique("nobody"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"));
    }

    @Test
    void successfulLoginsDoNotCountTowardsTheLoginLimit() throws Exception {
        User user = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        for (int i = 0; i < 8; i++) {
            mockMvc.perform(post("/api/v1/auth/login").header("X-Forwarded-For", "198.18.200.1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"identifier\":\"%s\",\"password\":\"%s\"}".formatted(user.getEmail(), PASSWORD)))
                    .andExpect(status().isOk());
        }
        // Failed attempts still count: the sixth failure in a row is refused
        for (int i = 0; i < 5; i++) {
            login(user.getEmail(), "wrong-password").andExpect(status().isUnauthorized());
        }
        login(user.getEmail(), PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void oversizedBodyIsRejectedBeforeItIsRead() throws Exception {
        String huge = "{\"identifier\":\"" + "a".repeat(1_100_000) + "\",\"password\":\"x\"}";
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", randomIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(huge))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(containsString("too large")));
    }
}
