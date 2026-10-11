package com.pulseport.member.importing;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.platform.BillingCycle;
import com.pulseport.platform.SubscriptionPlan;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.5 bulk import: mixed files, duplicates, plan names, member limit, formula sanitising, scope. */
class MemberImportIntegrationTest extends IntegrationTestSupport {

    private static final String IMPORT = "/api/v1/manage/members/import";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final List<String> HEADER = ImportColumns.ALL;

    @Autowired private GymSubscriptionRepository gymSubscriptionRepository;
    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;
    private MembershipPlan monthly;
    private String admin1;

    @BeforeEach
    void setUp() throws Exception {
        clearInvocations(emailService);
        fx = createTenantFixture();
        approvedGym(fx.gymA().gym(), null);
        approvedGym(fx.gymB().gym(), null);
        monthly = membershipPlanRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId())
                .accessType(AccessType.ALL_BRANCHES).name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500")).build());
        admin1 = accessTokenFor(fx.gymA().branch1().admin());
    }

    private void approvedGym(Gym gym, Integer maxMembers) {
        gym.setGymCode("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase());
        gymRepository.save(gym);
        SubscriptionPlan plan = subscriptionPlanRepository.save(SubscriptionPlan.builder().name(unique("Plan"))
                .billingCycle(BillingCycle.MONTHLY).price(new BigDecimal("999.00")).maxBranches(5).maxMembers(maxMembers).build());
        gymSubscriptionRepository.save(GymSubscription.builder().gymId(gym.getId()).planId(plan.getId())
                .startDate(TODAY.minusDays(1)).endDate(TODAY.plusDays(29)).graceEndDate(TODAY.plusDays(36))
                .status(SubscriptionStatus.ACTIVE).amountPaid(new BigDecimal("999.00")).build());
    }

    /** A row in template column order. */
    private List<Object> row(String name, String phone, String email, String plan, Object start, Object end, Object amount, String notes) {
        return Arrays.asList(name, phone, email, "MALE", "1990-05-01", plan, start, end, amount, notes);
    }

    private static byte[] xlsx(List<String> header, List<List<Object>> rows) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Workbook workbook = new Workbook(out, "test", "1.0");
        Worksheet sheet = workbook.newWorksheet("Members");
        for (int c = 0; c < header.size(); c++) {
            sheet.value(0, c, header.get(c));
        }
        for (int r = 0; r < rows.size(); r++) {
            List<Object> values = rows.get(r);
            for (int c = 0; c < values.size(); c++) {
                Object v = values.get(c);
                if (v instanceof Number n) {
                    sheet.value(r + 1, c, n);
                } else if (v instanceof LocalDate d) {
                    sheet.value(r + 1, c, d);
                    sheet.style(r + 1, c).format("yyyy-mm-dd").set();
                } else if (v != null) {
                    sheet.value(r + 1, c, v.toString());
                }
            }
        }
        workbook.finish();
        return out.toByteArray();
    }

    private ResultActions upload(String token, byte[] file, Long branchId) throws Exception {
        var request = multipart(IMPORT).file(new MockMultipartFile("file", "members.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", file)).header("Authorization", bearer(token));
        if (branchId != null) {
            request.param("branchId", String.valueOf(branchId));
        }
        return mockMvc.perform(request);
    }

    private static String email() {
        return UUID.randomUUID().toString().substring(0, 8) + "@import.example";
    }

    private static String phone(int i) {
        return "98" + String.format("%08d", (Math.abs(UUID.randomUUID().hashCode()) % 90_000_000) + i);
    }

    @Test
    @DisplayName("mixed file: valid rows imported with codes, memberships and set-password emails; invalid rows explained")
    void mixedFile() throws Exception {
        String e1 = email();
        String e2 = email();
        String existing = fx.gymB().owner().getEmail();
        List<List<Object>> rows = new ArrayList<>();
        rows.add(row("Asha Patil", phone(1), e1, monthly.getName(), TODAY.minusDays(10), null, 1500, "Cash"));       // valid, Excel date
        rows.add(row("Vikram Rao", phone(2), e2, monthly.getName().toUpperCase(), TODAY.toString(), TODAY.plusDays(89).toString(), "2000.50", null)); // valid, text dates
        rows.add(row("Bad Phone", "12345", email(), monthly.getName(), TODAY.toString(), null, null, null));
        rows.add(row("No Plan", phone(3), email(), "Platinum Forever", TODAY.toString(), null, null, null));
        rows.add(row("Dup In File", phone(4), e1, monthly.getName(), TODAY.toString(), null, null, null));
        rows.add(row("Taken Email", phone(5), existing, monthly.getName(), TODAY.toString(), null, null, null));
        rows.add(row("=HYPERLINK(\"http://evil\")", phone(6), "not-an-email", monthly.getName(), TODAY.toString(), null, null, "+SUM(A1)"));
        rows.add(row("Bad Date", phone(7), email(), monthly.getName(), "11/10/2026", null, null, null));
        rows.add(Arrays.asList(null, null, null, null, null, null, null, null, null, null)); // empty: skipped

        String body = upload(admin1, xlsx(HEADER, rows), fx.gymA().branch2().branch().getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRows").value(8))
                .andExpect(jsonPath("$.data.imported").value(2))
                .andExpect(jsonPath("$.data.rejected").value(6))
                .andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch1().branch().getId()))
                .andExpect(jsonPath("$.data.errors[0].row").value(4))
                .andReturn().getResponse().getContentAsString();
        List<String> reasons = JsonPath.read(body, "$.data.errors[*].reason");
        assertThat(reasons).anySatisfy(r -> assertThat(r).contains("10-digit"))
                .anySatisfy(r -> assertThat(r).contains("Platinum Forever"))
                .anySatisfy(r -> assertThat(r).isEqualTo("Duplicate email in the file"))
                .anySatisfy(r -> assertThat(r).isEqualTo("Email is already registered"))
                .anySatisfy(r -> assertThat(r).isEqualTo("Invalid email"))
                .anySatisfy(r -> assertThat(r).contains("YYYY-MM-DD"));

        User asha = userRepository.findByEmailIgnoreCase(e1).orElseThrow();
        assertThat(asha.getStatus()).isEqualTo("ACTIVE");
        assertThat(asha.getRole()).isEqualTo(Role.MEMBER);
        assertThat(asha.getBranchId()).isEqualTo(fx.gymA().branch1().branch().getId());
        assertThat(asha.getUserCode()).matches(fx.gymA().gym().getGymCode() + "-M\\d{4}");
        MemberMembership m = memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(asha.getId()).get(0);
        assertThat(m.getStartDate()).isEqualTo(TODAY.minusDays(10));
        assertThat(m.getEndDate()).isEqualTo(TODAY.plusDays(19));
        assertThat(m.getAmount()).isEqualByComparingTo("1500");
        assertThat(memberProfileRepository.findById(asha.getId()).orElseThrow().getHealthDataConsent()).isFalse();
        User vikram = userRepository.findByEmailIgnoreCase(e2).orElseThrow();
        assertThat(memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(vikram.getId()).get(0).getEndDate())
                .isEqualTo(TODAY.plusDays(89));

        // Cannot log in until the password is set from the emailed link
        login(e1, PASSWORD).andExpect(status().isUnauthorized());
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendSetPasswordLink(anyString(), anyString(), eq(fx.gymA().gym().getName()), anyString(), link.capture());
        String ashaLink = link.getAllValues().stream().filter(l -> l.contains("token=")).findFirst().orElseThrow();
        String token = ashaLink.substring(ashaLink.indexOf("token=") + 6);
        // Each link belongs to one member: try both
        for (String l : link.getAllValues()) {
            String t = l.substring(l.indexOf("token=") + 6);
            mockMvc.perform(post("/api/v1/auth/set-password").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"token\": \"%s\", \"password\": \"Imported-Pass-1\"}".formatted(t))).andExpect(status().isOk());
        }
        assertThat(token).hasSize(64);
        login(e1, "Imported-Pass-1").andExpect(status().isOk()).andExpect(jsonPath("$.data.user.userCode").value(asha.getUserCode()));

        List<AuditLog> audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("BRANCH", fx.gymA().branch1().branch().getId());
        assertThat(audit).extracting(AuditLog::getAction).contains("MEMBERS_IMPORTED");

        // The error file: every rejected row with its reason; formulas neutralised
        String fileId = JsonPath.read(body, "$.data.errorFileId");
        byte[] errors = mockMvc.perform(get(IMPORT + "/errors/{id}", fileId).header("Authorization", bearer(admin1)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(errors))) {
            List<Row> sheet = wb.getFirstSheet().read();
            assertThat(sheet).hasSize(7);
            assertThat(sheet.get(0).getCellText(HEADER.size() + 1)).isEqualTo("error");
            Row formulaRow = sheet.stream().filter(r -> r.getCellText(0).contains("HYPERLINK")).findFirst().orElseThrow();
            assertThat(formulaRow.getCellText(0)).startsWith("'=");
            assertThat(formulaRow.getCellText(HEADER.indexOf(ImportColumns.NOTES))).startsWith("'+");
        }
        // Another gym cannot fetch it
        mockMvc.perform(get(IMPORT + "/errors/{id}", fileId).header("Authorization", bearer(accessTokenFor(fx.gymB().owner()))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("phones already used by a member of the gym are rejected; members of other gyms do not count")
    void phoneUniqueWithinGym() throws Exception {
        String usedHere = "9811100001";
        User existing = fx.gymA().branch2().members().get(0);
        existing.setPhone(usedHere);
        userRepository.save(existing);
        User otherGym = fx.gymB().branch1().members().get(0);
        otherGym.setPhone("9811100002");
        userRepository.save(otherGym);

        upload(admin1, xlsx(HEADER, List.of(
                        row("Same Phone", usedHere, email(), monthly.getName(), TODAY.toString(), null, null, null),
                        row("Other Gym Phone", "9811100002", email(), monthly.getName(), TODAY.toString(), null, null, null),
                        row("Dup Phone", "9811100002", email(), monthly.getName(), TODAY.toString(), null, null, null))), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imported").value(1))
                .andExpect(jsonPath("$.data.errors[0].reason").value("Phone already belongs to a member of this gym"))
                .andExpect(jsonPath("$.data.errors[1].reason").value("Duplicate phone in the file"));
    }

    @Test
    @DisplayName("the gym's member limit is respected: rows beyond it are rejected")
    void memberLimit() throws Exception {
        approvedGym(fx.gymA().gym(), 7); // 6 active members already; this newer period wins
        upload(admin1, xlsx(HEADER, List.of(
                        row("One", phone(1), email(), monthly.getName(), TODAY.toString(), null, null, null),
                        row("Two", phone(2), email(), monthly.getName(), TODAY.toString(), null, null, null),
                        row("Three", phone(3), email(), monthly.getName(), TODAY.toString(), null, null, null))), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imported").value(1))
                .andExpect(jsonPath("$.data.rejected").value(2))
                .andExpect(jsonPath("$.data.errors[0].reason").value("Member limit of your plan reached"));
    }

    @Test
    @DisplayName("owner must choose a branch of their gym; file problems are rejected as a whole")
    void branchAndFileValidation() throws Exception {
        String owner = accessTokenFor(fx.gymA().owner());
        byte[] good = xlsx(HEADER, List.of(row("Asha", phone(1), email(), monthly.getName(), TODAY.toString(), null, null, null)));
        upload(owner, good, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("branchId"));
        upload(owner, good, fx.gymB().branch1().branch().getId()).andExpect(status().isNotFound());
        upload(owner, good, fx.gymA().branch2().branch().getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch2().branch().getId()));

        upload(owner, "not a spreadsheet".getBytes(), fx.gymA().branch2().branch().getId())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("file"));
        upload(owner, xlsx(List.of("full_name", "phone"), List.of()), fx.gymA().branch2().branch().getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Missing columns")));

        // A small archive that unpacks to 40 MB is refused before parsing
        ByteArrayOutputStream bomb = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bomb)) {
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < 40; i++) {
                zip.write(zeros);
            }
            zip.closeEntry();
        }
        assertThat(bomb.size()).isLessThan(200_000);
        upload(owner, bomb.toByteArray(), fx.gymA().branch2().branch().getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("unpacked")));
    }

    @Test
    @DisplayName("template download, and only staff may import")
    void templateAndRoles() throws Exception {
        byte[] template = mockMvc.perform(get(IMPORT + "/template").header("Authorization", bearer(admin1)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(template))) {
            Row header = wb.getFirstSheet().read().get(0);
            List<String> names = new ArrayList<>();
            for (int c = 0; c < header.getCellCount(); c++) {
                names.add(header.getCellText(c));
            }
            assertThat(names).containsExactlyElementsOf(HEADER);
            assertThat(wb.findSheet("Instructions")).isPresent();
        }
        for (User user : List.of(fx.gymA().branch1().members().get(0), createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            String token = accessTokenFor(user);
            mockMvc.perform(get(IMPORT + "/template").header("Authorization", bearer(token))).andExpect(status().isForbidden());
            upload(token, xlsx(HEADER, List.of()), null).andExpect(status().isForbidden());
        }
    }
}
