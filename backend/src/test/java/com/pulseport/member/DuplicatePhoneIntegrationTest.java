package com.pulseport.member;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;
import com.pulseport.member.importing.ImportColumns;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 1 #7 (D68): shared phones within a gym are warned about and confirmed, never blocked; one written form. */
class DuplicatePhoneIntegrationTest extends IntegrationTestSupport {

    private static final String IMPORT = "/api/v1/manage/members/import";

    @Autowired private MembershipPlanRepository membershipPlanRepository;

    private TenantFixture fx;
    private Branch branch1;
    private Branch branch2;
    private MembershipPlan monthly;
    private String owner;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        Gym gym = fx.gymA().gym();
        gym.setGymCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        subscribeGym(gym);
        branch1 = fx.gymA().branch1().branch();
        branch2 = fx.gymA().branch2().branch();
        monthly = membershipPlanRepository.save(MembershipPlan.builder().gymId(gym.getId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500")).build());
        owner = bearer(accessTokenFor(fx.gymA().owner()));
    }

    private static String phone() {
        return "7" + String.format("%09d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L));
    }

    private User member(Branch branch, String phone) {
        return createUser(Role.MEMBER, branch.getGymId(), branch.getId(), "ACTIVE", phone);
    }

    @Test
    @DisplayName("self-registration with a used phone is allowed; the pending list shows the match within the caller's scope")
    void selfRegistrationFlagged() throws Exception {
        String phone = phone();
        User existing = member(branch1, phone);
        String body = mockMvc.perform(post("/api/v1/public/join/{token}", branch2.getMemberQrToken())
                        .header("X-Forwarded-For", "198.19.%d.%d".formatted(UUID.randomUUID().hashCode() & 0xFF, UUID.randomUUID().hashCode() & 0xFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "Neha Joshi", "email": "%s", "phone": "0%s", "password": "%s",
                                 "gender": "FEMALE", "dateOfBirth": "1996-02-10", "healthDataConsent": true}
                                """.formatted(unique("neha") + "@example.com", phone, PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long pendingId = ((Number) JsonPath.read(body, "$.data.memberId")).longValue();
        assertThat(userRepository.findById(pendingId).orElseThrow().getPhone()).as("stored canonical").isEqualTo(phone);

        String item = "$.data.items[?(@.id == %d)]".formatted(pendingId);
        mockMvc.perform(get("/api/v1/manage/approvals").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath(item + ".phoneMatch.members[0].memberCode").value(existing.getUserCode()))
                .andExpect(jsonPath(item + ".phoneMatch.inOtherBranch").value(false));
        // The Branch Admin of branch 2 sees the pending member, and only that another branch has the phone
        mockMvc.perform(get("/api/v1/manage/approvals").header("Authorization", bearer(accessTokenFor(fx.gymA().branch2().admin()))))
                .andExpect(jsonPath(item + ".phoneMatch.members[0]").isEmpty())
                .andExpect(jsonPath(item + ".phoneMatch.inOtherBranch").value(true));
        // Members without a shared phone have no match
        User alone = createUser(Role.MEMBER, branch1.getGymId(), branch1.getId(), "PENDING", phone());
        mockMvc.perform(get("/api/v1/manage/approvals").header("Authorization", owner))
                .andExpect(jsonPath("$.data.items[?(@.id == %d)].phoneMatch".formatted(alone.getId())).value(contains(nullValue())));
    }

    @Test
    @DisplayName("staff edit to another member's phone needs confirmation; keeping a shared phone does not")
    void staffEdit() throws Exception {
        String phone = phone();
        member(branch1, phone);
        User other = member(branch1, phone());
        String edit = """
                {"fullName": "Edited Name", "phone": "%s"%s}
                """;
        mockMvc.perform(put("/api/v1/manage/members/{id}", other.getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(edit.formatted("91" + phone, "")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PHONE_IN_USE"));
        assertThat(userRepository.findById(other.getId()).orElseThrow().getPhone()).isNotEqualTo(phone);

        mockMvc.perform(put("/api/v1/manage/members/{id}", other.getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(edit.formatted(phone, ", \"confirmDuplicatePhone\": true")))
                .andExpect(status().isOk());
        assertThat(userRepository.findById(other.getId()).orElseThrow().getPhone()).isEqualTo(phone);
        // Now shared: editing the name again asks nothing
        mockMvc.perform(put("/api/v1/manage/members/{id}", other.getId()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(edit.formatted(phone, "")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("sign-in with a phone in any written form")
    void signInNormalised() throws Exception {
        String phone = phone();
        member(branch1, phone);
        login("+91 " + phone.substring(0, 5) + " " + phone.substring(5), PASSWORD).andExpect(status().isOk());
        login("0" + phone, PASSWORD).andExpect(status().isOk());
    }

    private byte[] xlsx(List<List<String>> rows) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Workbook workbook = new Workbook(out, "test", "1.0");
        Worksheet sheet = workbook.newWorksheet("Members");
        for (int c = 0; c < ImportColumns.ALL.size(); c++) {
            sheet.value(0, c, ImportColumns.ALL.get(c));
        }
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < rows.get(r).size(); c++) {
                if (rows.get(r).get(c) != null) sheet.value(r + 1, c, rows.get(r).get(c));
            }
        }
        workbook.finish();
        return out.toByteArray();
    }

    private List<String> row(String phone, String email) {
        return java.util.Arrays.asList("Import Person", phone, email, "MALE", "1990-05-01", monthly.getName(),
                java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).toString(), null, null, null);
    }

    private ResultActions upload(String path, byte[] file, Boolean allow) throws Exception {
        var request = multipart(path).file(new MockMultipartFile("file", "members.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", file)).header("Authorization", owner)
                .param("branchId", String.valueOf(branch1.getId()));
        if (allow != null) request.param("allowDuplicatePhones", allow.toString());
        return mockMvc.perform(request);
    }

    @Test
    @DisplayName("import: the check lists shared phones (gym and file); the import rejects them unless allowed")
    void importCheckAndFlag() throws Exception {
        String used = phone();
        User existing = member(branch2, used);
        String repeated = phone();
        String fresh = phone();
        String e1 = unique("i1") + "@import.example";
        byte[] file = xlsx(List.of(
                row("+91 " + used, e1),                               // row 2: phone of a member of the gym
                row(repeated, unique("i2") + "@import.example"),      // row 3
                row("0" + repeated, unique("i3") + "@import.example"), // row 4: same phone as row 3
                row(fresh, unique("i4") + "@import.example"),          // row 5: fine
                row("12345", unique("i5") + "@import.example")));      // row 6: invalid

        upload(IMPORT + "/check", file, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRows").value(5))
                .andExpect(jsonPath("$.data.importable").value(4))
                .andExpect(jsonPath("$.data.rejected").value(1))
                .andExpect(jsonPath("$.data.errors[0].row").value(6))
                // D82: columns, the row values and the bad cell, and the error workbook
                .andExpect(jsonPath("$.data.columns[1].key").value("phone"))
                .andExpect(jsonPath("$.data.columns[1].label").value("Phone"))
                .andExpect(jsonPath("$.data.errors[0].values.phone").value("12345"))
                .andExpect(jsonPath("$.data.errors[0].fieldErrors[0].field").value("phone"))
                .andExpect(jsonPath("$.data.errorFileId").isNotEmpty())
                .andExpect(jsonPath("$.data.phoneWarnings", hasSize(2)))
                .andExpect(jsonPath("$.data.phoneWarnings[0].row").value(2))
                .andExpect(jsonPath("$.data.phoneWarnings[0].phone").value(used))
                .andExpect(jsonPath("$.data.phoneWarnings[0].match.members[0].memberCode").value(existing.getUserCode()))
                .andExpect(jsonPath("$.data.phoneWarnings[0].sameAsRow").value(nullValue()))
                .andExpect(jsonPath("$.data.phoneWarnings[1].row").value(4))
                .andExpect(jsonPath("$.data.phoneWarnings[1].sameAsRow").value(3))
                .andExpect(jsonPath("$.data.phoneWarnings[1].match").value(nullValue()));
        assertThat(userRepository.existsByEmailIgnoreCase(e1)).as("the check saves nothing").isFalse();

        // Not allowed: rows 2 and 4 rejected with the old reasons
        upload(IMPORT, file, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imported").value(2))
                .andExpect(jsonPath("$.data.errors[?(@.row == 2)].reason").value("Phone already belongs to a member of this gym"))
                .andExpect(jsonPath("$.data.errors[?(@.row == 4)].reason").value("Duplicate phone in the file"));
    }

    @Test
    @DisplayName("import with allowDuplicatePhones adds the shared phones, stored canonical")
    void importAllowed() throws Exception {
        String used = phone();
        member(branch1, used);
        String e1 = unique("a1") + "@import.example";
        String e2 = unique("a2") + "@import.example";
        upload(IMPORT, xlsx(List.of(row("+91-" + used, e1), row(used, e2))), true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imported").value(2))
                .andExpect(jsonPath("$.data.rejected").value(0));
        assertThat(userRepository.findByEmailIgnoreCase(e1).orElseThrow().getPhone()).isEqualTo(used);
    }
}
