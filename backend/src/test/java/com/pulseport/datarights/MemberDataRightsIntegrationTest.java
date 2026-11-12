package com.pulseport.datarights;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantDataSeeder;
import com.pulseport.support.TenantFixture;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M6.2: the member's data export, deletion requests and their processing by staff (scope, anonymisation, audit). */
class MemberDataRightsIntegrationTest extends IntegrationTestSupport {

    private static final String REQUESTS = "/api/v1/manage/delete-requests";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private User member;
    private User neighbour;
    private String memberToken;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        member = fx.gymA().branch1().members().get(0);
        neighbour = fx.gymA().branch1().members().get(1);
        TenantDataSeeder.seedMember(jdbc, member, fx.gymA().branch2().branch().getId());
        TenantDataSeeder.seedMember(jdbc, neighbour, null);
        memberToken = bearer(accessTokenFor(member));
    }

    private int count(String table, String column, Long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, id);
    }

    private Long requestDeletion(String token, String reason) throws Exception {
        String body = mockMvc.perform(post("/api/v1/me/delete-request").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + reason + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    // ---- Data export -----------------------------------------------------------------------

    @Test
    @DisplayName("JSON export holds the member's own rows of every table, sleep times included, no password hash, nobody else's data")
    void jsonExport() throws Exception {
        // D91: the parts and exercises of the member's workout (effort is a workout_logs column), and a neighbour's
        Long squat = jdbc.queryForObject("SELECT id FROM exercises WHERE name = 'Squat'", Long.class);
        for (User u : List.of(member, neighbour)) {
            Long workout = jdbc.queryForObject("SELECT MIN(id) FROM workout_logs WHERE member_id = ?", Long.class, u.getId());
            jdbc.update("UPDATE workout_logs SET effort = 4 WHERE id = ?", workout);
            jdbc.update("INSERT INTO workout_log_body_parts (workout_log_id, body_part) VALUES (?, 'LEGS')", workout);
            jdbc.update("INSERT INTO workout_log_exercises (workout_log_id, position, exercise_id, sets, reps, weight_kg) "
                    + "VALUES (?, 0, ?, 5, 5, 80.5)", workout, squat);
        }
        MockHttpServletResponse response = mockMvc.perform(get("/api/v1/me/data-export").header("Authorization", memberToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("my-data")))
                .andReturn().getResponse();
        assertThat(response.getContentType()).startsWith("application/json");
        String json = response.getContentAsString(StandardCharsets.UTF_8);
        JsonNode tables = new ObjectMapper().readTree(json).get("tables");

        for (MemberDataExportService.MemberTable table : MemberDataExportService.TABLES) {
            assertThat(tables.has(table.name())).as(table.name()).isTrue();
        }
        assertThat(tables.get("users")).hasSize(1);
        assertThat(tables.at("/users/0/email").asText()).isEqualTo(member.getEmail());
        assertThat(tables.at("/users/0").has("password_hash")).isFalse();
        assertThat(tables.get("daily_health_logs")).hasSize(1);
        assertThat(tables.at("/daily_health_logs/0/sleep_start").asText()).isNotBlank();
        assertThat(tables.get("workout_logs")).hasSize(1);
        assertThat(tables.at("/workout_logs/0/effort").asInt()).isEqualTo(4);
        assertThat(tables.get("workout_log_body_parts")).hasSize(1);
        assertThat(tables.at("/workout_log_body_parts/0/body_part").asText()).isEqualTo("LEGS");
        assertThat(tables.get("workout_log_exercises")).hasSize(1);
        assertThat(tables.at("/workout_log_exercises/0/exercise_name").asText()).isEqualTo("Squat");
        assertThat(tables.at("/workout_log_exercises/0/sets").asInt()).isEqualTo(5);
        assertThat(tables.at("/workout_log_exercises/0/weight_kg").decimalValue()).isEqualByComparingTo("80.5");
        assertThat(tables.at("/workout_log_exercises/0/workout_log_id").asLong())
                .isEqualTo(tables.at("/workout_logs/0/id").asLong());
        assertThat(tables.get("weight_logs")).hasSize(1);
        assertThat(tables.get("ai_messages")).hasSize(1);
        assertThat(tables.get("member_branch_transfers")).hasSize(1);
        assertThat(tables.get("member_memberships")).hasSize(1);
        assertThat(json).doesNotContain(neighbour.getEmail()).doesNotContain(TenantDataSeeder.SECRET_HASH_MARKER);

        assertThat(auditLogRepository.findAll()).anyMatch(a -> "MEMBER_DATA_EXPORTED".equals(a.getAction())
                && member.getId().equals(a.getTargetId()));
    }

    @Test
    @DisplayName("XLSX export has one sheet per table; an unknown format is 400; staff cannot use the member export")
    void xlsxExportAndValidation() throws Exception {
        byte[] xlsx = mockMvc.perform(get("/api/v1/me/data-export").param("format", "xlsx").header("Authorization", memberToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            List<String> sheets = wb.getSheets().map(Sheet::getName).toList();
            List<String> expected = new java.util.ArrayList<>(MemberDataExportService.TABLES.stream().map(MemberDataExportService.MemberTable::name).toList());
            MemberDataExportService.JOINED.forEach(t -> expected.add(t.name()));
            assertThat(sheets).containsExactlyElementsOf(expected);
            assertThat(sheets).contains("workout_log_body_parts", "workout_log_exercises");
            List<org.dhatim.fastexcel.reader.Row> users = wb.getSheets().filter(s -> s.getName().equals("users")).findFirst()
                    .orElseThrow().read();
            assertThat(users).hasSize(2);
            assertThat(users.get(0).stream().map(c -> c == null ? "" : c.getText()).toList()).contains("email").doesNotContain("password_hash");
        }

        mockMvc.perform(get("/api/v1/me/data-export").param("format", "csv").header("Authorization", memberToken))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        mockMvc.perform(get("/api/v1/me/data-export").header("Authorization", bearer(accessTokenFor(fx.gymA().owner()))))
                .andExpect(status().isForbidden());
    }

    // ---- Requests --------------------------------------------------------------------------

    @Test
    @DisplayName("a member requests deletion once; staff of the branch and the owner are notified; a second request is 409")
    void requestOnce() throws Exception {
        mockMvc.perform(get("/api/v1/me/delete-request").header("Authorization", memberToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").doesNotExist());

        Long id = requestDeletion(memberToken, "Moving to another city");

        mockMvc.perform(post("/api/v1/me/delete-request").header("Authorization", memberToken))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DUPLICATE"));
        mockMvc.perform(get("/api/v1/me/delete-request").header("Authorization", memberToken))
                .andExpect(jsonPath("$.data.id").value(id)).andExpect(jsonPath("$.data.reason").value("Moving to another city"));

        for (User staff : List.of(fx.gymA().branch1().admin(), fx.gymA().owner())) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND type = 'ACCOUNT_DELETION_REQUESTED'",
                    Integer.class, staff.getId())).isEqualTo(1);
        }
        assertThat(count("notifications", "user_id", fx.gymA().branch2().admin().getId())).isZero();
    }

    @Test
    @DisplayName("tenant isolation: list and decisions follow the member's current branch; other gyms and branches get 404 or nothing")
    void scope() throws Exception {
        Long id = requestDeletion(memberToken, "x");
        String ownerA = bearer(accessTokenFor(fx.gymA().owner()));
        String adminA1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        String adminA2 = bearer(accessTokenFor(fx.gymA().branch2().admin()));
        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));

        mockMvc.perform(get(REQUESTS).header("Authorization", ownerA)).andExpect(jsonPath("$.data.items[*].id",
                org.hamcrest.Matchers.hasItem(id.intValue())));
        mockMvc.perform(get(REQUESTS).param("status", "PENDING").header("Authorization", adminA1))
                .andExpect(jsonPath("$.data.items[0].id").value(id))
                .andExpect(jsonPath("$.data.items[0].branchName").value(fx.gymA().branch1().branch().getName()));
        mockMvc.perform(get(REQUESTS).header("Authorization", adminA2)).andExpect(jsonPath("$.data.totalItems").value(0));
        mockMvc.perform(get(REQUESTS).param("branchId", fx.gymA().branch1().branch().getId().toString())
                .header("Authorization", adminA2)).andExpect(jsonPath("$.data.totalItems").value(0));
        mockMvc.perform(get(REQUESTS).header("Authorization", ownerB)).andExpect(jsonPath("$.data.totalItems").value(0));
        mockMvc.perform(get(REQUESTS).param("branchId", fx.gymA().branch1().branch().getId().toString())
                .header("Authorization", ownerB)).andExpect(status().isNotFound());

        for (String outsider : List.of(adminA2, ownerB)) {
            mockMvc.perform(patch(REQUESTS + "/{id}/approve", id).header("Authorization", outsider)).andExpect(status().isNotFound());
            mockMvc.perform(patch(REQUESTS + "/{id}/reject", id).header("Authorization", outsider)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"no\"}")).andExpect(status().isNotFound());
        }
        mockMvc.perform(get(REQUESTS).header("Authorization", memberToken)).andExpect(status().isForbidden());
        mockMvc.perform(patch(REQUESTS + "/{id}/approve", id).header("Authorization", memberToken)).andExpect(status().isForbidden());
        assertThat(count("daily_health_logs", "member_id", member.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("approval anonymises the member: personal data and logs gone, memberships kept, sign-in and staff access end")
    void approveAnonymises() throws Exception {
        Long id = requestDeletion(memberToken, "Please delete");
        String adminA1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        String oldEmail = member.getEmail();

        mockMvc.perform(patch(REQUESTS + "/{id}/approve", id).header("Authorization", adminA1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DONE"));

        for (var e : AccountDeletionService.MEMBER_DATA.entrySet()) {
            assertThat(count(e.getKey(), e.getValue(), member.getId())).as(e.getKey()).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_otps WHERE email = ?", Integer.class, oldEmail)).isZero();
        assertThat(count("member_memberships", "member_id", member.getId())).isEqualTo(1);
        assertThat(count("member_branch_transfers", "member_id", member.getId())).isEqualTo(1);
        var user = jdbc.queryForMap("SELECT full_name, email, phone, status, password_hash, anonymized_at FROM users WHERE id = ?",
                member.getId());
        assertThat(user.get("full_name")).isEqualTo(AccountDeletionService.DELETED_NAME);
        assertThat((String) user.get("email")).endsWith("@deleted.invalid");
        assertThat(user.get("phone")).isNull();
        assertThat(user.get("status")).isEqualTo("INACTIVE");
        assertThat(user.get("anonymized_at")).isNotNull();
        var profile = jdbc.queryForMap("SELECT gender, height_cm, emergency_contact, health_data_consent, ai_buddy_enabled "
                + "FROM member_profiles WHERE user_id = ?", member.getId());
        assertThat(profile.get("gender")).isNull();
        assertThat(profile.get("emergency_contact")).isNull();
        assertThat(profile.get("health_data_consent")).isEqualTo(false);
        // the neighbour is untouched
        assertThat(count("daily_health_logs", "member_id", neighbour.getId())).isEqualTo(1);

        mockMvc.perform(get("/api/v1/me/home").header("Authorization", memberToken)).andExpect(status().isForbidden());
        login(oldEmail, PASSWORD).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/manage/members/{id}", member.getId()).header("Authorization", adminA1))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/manage/members/{id}/status", member.getId()).header("Authorization", adminA1)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/manage/members").param("size", "100").header("Authorization", adminA1))
                .andExpect(jsonPath("$.data.items[*].id", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(member.getId().intValue()))));
        mockMvc.perform(get(REQUESTS).header("Authorization", adminA1))
                .andExpect(jsonPath("$.data.items[0].fullName").value(AccountDeletionService.DELETED_NAME));

        mockMvc.perform(patch(REQUESTS + "/{id}/approve", id).header("Authorization", adminA1))
                .andExpect(status().isNotFound()); // the anonymised member is out of every staff scope
        verify(emailService, timeout(2000)).sendNotification(eq(oldEmail), eq("Your account has been deleted"), anyString());
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "MEMBER_DELETION_APPROVED".equals(a.getAction())
                && id.equals(a.getTargetId()) && !String.valueOf(a.getDetails()).contains(oldEmail));
    }

    @Test
    @DisplayName("rejection needs a reason, tells the member and allows a new request; a processed request cannot be decided again")
    void reject() throws Exception {
        Long id = requestDeletion(memberToken, "x");
        String ownerA = bearer(accessTokenFor(fx.gymA().owner()));

        mockMvc.perform(patch(REQUESTS + "/{id}/reject", id).header("Authorization", ownerA)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        mockMvc.perform(patch(REQUESTS + "/{id}/reject", id).header("Authorization", ownerA)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Membership fees are due\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REJECTED"));
        mockMvc.perform(patch(REQUESTS + "/{id}/approve", id).header("Authorization", ownerA))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errorCode").value("INVALID_STATUS_TRANSITION"));

        mockMvc.perform(get("/api/v1/me/delete-request").header("Authorization", memberToken))
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectionReason").value("Membership fees are due"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND type = 'ACCOUNT_DELETION_REJECTED'",
                Integer.class, member.getId())).isEqualTo(1);
        verify(emailService, timeout(2000)).sendNotification(eq(member.getEmail()), eq("Deletion request not approved"),
                contains("Membership fees are due"));
        assertThat(count("daily_health_logs", "member_id", member.getId())).isEqualTo(1);

        requestDeletion(memberToken, "Asking again");
    }
}
