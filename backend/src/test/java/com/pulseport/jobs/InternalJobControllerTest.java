package com.pulseport.jobs;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalJobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String VALID_CRON_KEY = "test-cron-secret-12345678901234567890";
    private static final String WRONG_CRON_KEY = "wrong-cron-secret";

    @Test
    @DisplayName("POST /api/v1/internal/jobs/daily rejects requests with wrong cron key")
    void rejectsInvalidCronKey() throws Exception {
        mockMvc.perform(post("/api/v1/internal/jobs/daily")
                        .header("X-Cron-Key", WRONG_CRON_KEY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    @DisplayName("POST /api/v1/internal/jobs/daily rejects requests with missing cron key")
    void rejectsMissingCronKey() throws Exception {
        mockMvc.perform(post("/api/v1/internal/jobs/daily"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("POST /api/v1/internal/jobs/daily accepts valid key and returns ApiResponse envelope")
    void acceptsValidCronKey() throws Exception {
        mockMvc.perform(post("/api/v1/internal/jobs/daily")
                        .header("X-Cron-Key", VALID_CRON_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }
}
