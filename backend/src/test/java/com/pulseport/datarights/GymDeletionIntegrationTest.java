package com.pulseport.datarights;

import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.jobs.HardDeleteGymsStep;
import com.pulseport.jobs.StepResult;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantDataSeeder;
import com.pulseport.support.TenantFixture;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * M6.2: gym export, scheduled deletion, cancel, immediate hard delete with name confirmation, and the
 * daily job's hard delete after retention. Hard delete must remove the gym's rows from EVERY tenant table.
 */
class GymDeletionIntegrationTest extends IntegrationTestSupport {

    private static final String GYMS = "/api/v1/platform/gyms/";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private HardDeleteGymsStep hardDeleteGymsStep;

    private TenantFixture fx;
    private Gym gym;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        gym = fx.gymA().gym();
        for (User member : fx.gymA().branch1().members()) {
            TenantDataSeeder.seedMember(jdbc, member, fx.gymA().branch2().branch().getId());
        }
        TenantDataSeeder.seedMember(jdbc, fx.gymB().branch1().members().get(0), null);
        TenantDataSeeder.seedGym(jdbc, gym.getId(), fx.gymA().branch1().members().get(0));
        TenantDataSeeder.seedGym(jdbc, fx.gymB().gym().getId(), fx.gymB().branch1().members().get(0));
        admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
    }

    /** Every table with a gym_id column, from the database catalogue. */
    private Set<String> gymScopedTables() {
        return new HashSet<>(jdbc.queryForList("SELECT table_name FROM information_schema.columns WHERE table_schema = "
                + "current_schema() AND column_name = 'gym_id'", String.class));
    }

    private Map<String, Integer> rowsOf(Long gymId) {
        Map<String, Integer> rows = new HashMap<>();
        for (String table : gymScopedTables()) {
            rows.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE gym_id = ?", Integer.class, gymId));
        }
        return rows;
    }

    private void block() throws Exception {
        mockMvc.perform(patch(GYMS + "{id}/block", gym.getId()).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Not renewed\"}")).andExpect(status().isOk());
    }

    private void schedule() throws Exception {
        mockMvc.perform(patch(GYMS + "{id}/schedule-deletion", gym.getId()).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELETION_SCHEDULED"))
                .andExpect(jsonPath("$.data.deletionDueAt").isNotEmpty());
    }

    @Test
    @DisplayName("the table registry covers every table with a gym_id column (only audit_logs is kept)")
    void registryIsComplete() {
        Set<String> expected = TenantTables.DELETE_ORDER.stream().map(TenantTables.TenantTable::name).collect(Collectors.toSet());
        expected.addAll(TenantTables.KEPT);
        assertThat(gymScopedTables()).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    @DisplayName("schedule needs BLOCKED; scheduled users are locked out; cancel returns to BLOCKED with data intact")
    void scheduleAndCancel() throws Exception {
        mockMvc.perform(patch(GYMS + "{id}/schedule-deletion", gym.getId()).header("Authorization", admin))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
        block();
        schedule();
        login(fx.gymA().owner().getEmail(), PASSWORD).andExpect(jsonPath("$.errorCode").value("GYM_PENDING_DELETION"));
        mockMvc.perform(get(GYMS + "{id}", gym.getId()).header("Authorization", admin))
                .andExpect(jsonPath("$.data.deletionDueAt").isNotEmpty());

        mockMvc.perform(patch(GYMS + "{id}/cancel-deletion", gym.getId()).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Owner paid\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("BLOCKED"))
                .andExpect(jsonPath("$.data.deletionDueAt").doesNotExist());
        assertThat(rowsOf(gym.getId()).get("daily_health_logs")).isEqualTo(3);
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_DELETION_SCHEDULED".equals(a.getAction())
                && gym.getId().equals(a.getTargetId()));
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_DELETION_CANCELLED".equals(a.getAction())
                && gym.getId().equals(a.getTargetId()));
    }

    @Test
    @DisplayName("export is a ZIP of one XLSX per table with the gym's rows only, no secrets, and a README; audited")
    void export() throws Exception {
        byte[] zip = mockMvc.perform(get(GYMS + "{id}/export", gym.getId()).header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();

        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                entries.put(e.getName(), in.readAllBytes());
            }
        }
        assertThat(entries).containsKeys("00-gym.xlsx", "README.txt");
        assertThat(entries).hasSize(TenantTables.DELETE_ORDER.size() + 2);
        String users = entries.keySet().stream().filter(n -> n.endsWith("-users.xlsx")).findFirst().orElseThrow();
        List<Row> rows = rows(entries.get(users));
        assertThat(rows).hasSize(1 + fx.gymA().allUsers().size());
        String text = rows.stream().map(r -> r.stream().map(c -> c == null ? "" : c.getText()).collect(Collectors.joining("|")))
                .collect(Collectors.joining("\n"));
        assertThat(text).contains(fx.gymA().owner().getEmail()).doesNotContain(fx.gymB().owner().getEmail())
                .doesNotContain("password_hash").doesNotContain("$2a$");
        String branches = entries.keySet().stream().filter(n -> n.endsWith("-branches.xlsx")).findFirst().orElseThrow();
        assertThat(rows(entries.get(branches)).get(0).stream().map(c -> c == null ? "" : c.getText()).toList()).doesNotContain("member_qr_token");
        String logs = entries.keySet().stream().filter(n -> n.endsWith("-daily_health_logs.xlsx")).findFirst().orElseThrow();
        assertThat(rows(entries.get(logs))).hasSize(4);
        assertThat(new String(entries.get("README.txt"), StandardCharsets.UTF_8)).contains("daily_health_logs: 3");

        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_DATA_EXPORTED".equals(a.getAction())
                && gym.getId().equals(a.getTargetId()));
        mockMvc.perform(get(GYMS + "{id}/export", 999_999_999L).header("Authorization", admin)).andExpect(status().isNotFound());
    }

    private static List<Row> rows(byte[] xlsx) throws Exception {
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            return wb.getFirstSheet().read();
        }
    }

    @Test
    @DisplayName("delete now: only from DELETION_SCHEDULED, exact name required; removes the gym's rows from every tenant table")
    void deleteNow() throws Exception {
        Map<String, Integer> otherGymBefore = rowsOf(fx.gymB().gym().getId());
        mockMvc.perform(delete(GYMS + "{id}", gym.getId()).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmName\":\"" + gym.getName() + "\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));
        block();
        schedule();
        mockMvc.perform(delete(GYMS + "{id}", gym.getId()).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmName\":\"" + gym.getName().toUpperCase() + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("confirmName"));
        mockMvc.perform(delete(GYMS + "{id}", gym.getId()).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        assertThat(rowsOf(gym.getId()).get("users")).isPositive();

        Set<Long> userIds = new HashSet<>(TenantFixture.ids(fx.gymA().allUsers()));
        mockMvc.perform(delete(GYMS + "{id}", gym.getId()).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmName\":\" " + gym.getName() + " \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELETED"))
                .andExpect(jsonPath("$.data.purgedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.rowsDeleted.daily_health_logs").value(3));

        assertPurged(userIds);
        assertThat(rowsOf(fx.gymB().gym().getId())).isEqualTo(otherGymBefore);
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_DELETED".equals(a.getAction()) && gym.getId().equals(a.getTargetId()));
        mockMvc.perform(get(GYMS + "{id}/export", gym.getId()).header("Authorization", admin))
                .andExpect(status().isUnprocessableEntity());
    }

    private void assertPurged(Set<Long> userIds) {
        rowsOf(gym.getId()).forEach((table, n) -> {
            if (!TenantTables.KEPT.contains(table)) {
                assertThat(n).as("rows left in " + table).isZero();
            }
        });
        for (Long id : userIds) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id = ?", Integer.class, id)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?", Integer.class, id)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM set_password_tokens WHERE user_id = ?", Integer.class, id)).isZero();
        }
        for (User member : fx.gymA().branch1().members()) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_otps WHERE email = ?", Integer.class,
                    member.getEmail())).isZero();
        }
        var tomb = jdbc.queryForMap("SELECT status, email, owner_name, address, purged_at, deleted_at FROM gyms WHERE id = ?", gym.getId());
        assertThat(tomb.get("status")).isEqualTo("DELETED");
        assertThat((String) tomb.get("email")).endsWith("@deleted.invalid");
        assertThat(tomb.get("owner_name")).isEqualTo("Deleted");
        assertThat(tomb.get("purged_at")).isNotNull();
        assertThat(tomb.get("deleted_at")).isNotNull();
    }

    @Test
    @DisplayName("daily job: deletes gyms whose retention is over, leaves recent schedules, finishes interrupted purges; idempotent")
    void dailyJob() throws Exception {
        block();
        schedule();
        Set<Long> userIds = new HashSet<>(TenantFixture.ids(fx.gymA().allUsers()));
        LocalDate today = LocalDate.now();

        StepResult early = hardDeleteGymsStep.run(today);
        assertThat(early.failed()).isZero();
        assertThat(rowsOf(gym.getId()).get("users")).isPositive();

        int retention = platformSettingsRepository.current().getDeletionRetentionDays();
        jdbc.update("UPDATE gyms SET deletion_scheduled_at = now() - make_interval(days => ?) - interval '1 minute' WHERE id = ?",
                retention, gym.getId());
        // a DELETED gym whose purge was interrupted earlier
        Gym interrupted = fx.gymB().gym();
        jdbc.update("UPDATE gyms SET status = 'DELETED', deleted_at = now() WHERE id = ?", interrupted.getId());

        StepResult result = hardDeleteGymsStep.run(today);
        assertThat(result.failed()).isZero();
        assertThat(result.changed()).isGreaterThanOrEqualTo(2);
        assertPurged(userIds);
        rowsOf(interrupted.getId()).forEach((table, n) -> {
            if (!TenantTables.KEPT.contains(table)) {
                assertThat(n).as("rows left in " + table).isZero();
            }
        });
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_DELETED".equals(a.getAction())
                && gym.getId().equals(a.getTargetId()) && a.getActorUserId() == null);

        StepResult again = hardDeleteGymsStep.run(today);
        assertThat(again.failed()).isZero();
        assertThat(gymRepository.findById(gym.getId()).orElseThrow().getStatus()).isEqualTo(GymStatus.DELETED);
    }
}
