package com.pulseport.platform;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PlatformAuditLogIntegrationTest extends IntegrationTestSupport {

    private static final String AUDIT = "/api/v1/platform/audit-logs";
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Autowired private AuditLogRepository auditLogRepository;

    private String adminToken;
    private User admin;
    private Gym gym;
    private AuditLog approved;
    private AuditLog blockedLateEvening;
    private AuditLog blockedAfterMidnight;

    @BeforeEach
    void seed() throws Exception {
        admin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        adminToken = bearer(accessTokenFor(admin));
        gym = createGym(GymStatus.ACTIVE);
        approved = row("GYM_APPROVED", LocalDateTime.of(2026, 3, 10, 10, 0));
        blockedLateEvening = row("GYM_BLOCKED", LocalDateTime.of(2026, 3, 12, 23, 30));
        blockedAfterMidnight = row("GYM_BLOCKED", LocalDateTime.of(2026, 3, 13, 0, 10));
    }

    @Test
    @DisplayName("filter by gym returns its entries newest first, with actor and gym names resolved")
    void byGym() throws Exception {
        search("gymId", gym.getId().toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[*].id").value(contains(
                        blockedAfterMidnight.getId().intValue(), blockedLateEvening.getId().intValue(),
                        approved.getId().intValue())))
                .andExpect(jsonPath("$.data.items[0].actorName").value(admin.getFullName()))
                .andExpect(jsonPath("$.data.items[0].actorRole").value("PLATFORM_ADMIN"))
                .andExpect(jsonPath("$.data.items[0].gymName").value(gym.getName()))
                .andExpect(jsonPath("$.data.items[0].details.reason").value("test"));
    }

    @Test
    @DisplayName("action filter is case-insensitive")
    void byAction() throws Exception {
        search("gymId", gym.getId().toString(), "action", "gym_blocked")
                .andExpect(jsonPath("$.data.totalItems").value(2));
    }

    @Test
    @DisplayName("date range uses whole India-time days: 23:30 on the 12th is in, 00:10 on the 13th is out")
    void byDateRange() throws Exception {
        search("gymId", gym.getId().toString(), "from", "2026-03-11", "to", "2026-03-12")
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(blockedLateEvening.getId()));
        search("gymId", gym.getId().toString(), "from", "2026-03-13")
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(blockedAfterMidnight.getId()));
        search("gymId", gym.getId().toString(), "to", "2026-03-10")
                .andExpect(jsonPath("$.data.totalItems").value(1));
    }

    @Test
    @DisplayName("from after to, or a malformed date -> 400")
    void invalidRange() throws Exception {
        search("from", "2026-03-13", "to", "2026-03-12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("from"));
        search("from", "13-03-2026").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("a Gym Owner cannot read the audit log")
    void roles() throws Exception {
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));
        mockMvc.perform(get(AUDIT).header("Authorization", ownerToken)).andExpect(status().isForbidden());
    }

    private AuditLog row(String action, LocalDateTime istTime) {
        return auditLogRepository.save(AuditLog.builder()
                .actorUserId(admin.getId()).actorRole("PLATFORM_ADMIN").gymId(gym.getId())
                .action(action).targetType("GYM").targetId(gym.getId())
                .details(Map.of("reason", "test"))
                .createdAt(istTime.atZone(IST).toInstant())
                .build());
    }

    private ResultActions search(String... params) throws Exception {
        var request = get(AUDIT).header("Authorization", adminToken);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }
}
