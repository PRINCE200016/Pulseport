package com.pulseport.report;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.WorkoutLog;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M6.1: owner report downloads, their file contents, scope, consent, validation, row cap and audit. */
class OwnerReportIntegrationTest extends IntegrationTestSupport {

    private static final String REPORTS = "/api/v1/owner/reports/";
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String HINDI_BRANCH = "शक्ति फ़िटनेस कोरमंगला";
    private static final String HINDI_MEMBER = "प्रिया क्षत्रिय";

    @Autowired private MembershipPlanRepository membershipPlanRepository;
    @Autowired private MemberMembershipRepository memberMembershipRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private DailyHealthLogRepository dailyRepository;
    @Autowired private WorkoutLogRepository workoutRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private OwnerReportService ownerReportService;
    @Autowired private WorkoutTypeRepository workoutTypeRepository;

    private TenantFixture fx;
    private String owner;
    private User consenting;
    private User withdrawn;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        Branch branch1 = fx.gymA().branch1().branch();
        branch1.setName(HINDI_BRANCH);
        branchRepository.save(branch1);
        consenting = fx.gymA().branch1().members().get(0);
        consenting.setFullName(HINDI_MEMBER);
        userRepository.save(consenting);
        withdrawn = fx.gymA().branch1().members().get(1);

        MembershipPlan plan = membershipPlanRepository.save(MembershipPlan.builder().gymId(fx.gymA().gym().getId())
                .accessType(AccessType.ALL_BRANCHES).name(unique("Monthly")).durationDays(30).price(BigDecimal.TEN).build());
        membership(consenting, plan, TODAY.minusDays(25), TODAY.plusDays(5), "1500.00");  // due in the default window
        membership(withdrawn, plan, TODAY.minusDays(10), TODAY.plusDays(40), "2000.00"); // due later

        profile(consenting, true);
        profile(withdrawn, false); // consent withdrawn after logging
        log(consenting, TODAY, 4000, 420);
        log(consenting, TODAY.minusDays(1), 6000, 480);
        log(withdrawn, TODAY, 9000, 300);
        workoutRepository.save(WorkoutLog.builder().gymId(consenting.getGymId()).branchId(consenting.getBranchId())
                .memberId(consenting.getId()).logDate(TODAY).workoutTypeId(workoutTypeRepository.findAll().get(0).getId()).durationMinutes((short) 45).caloriesBurned(300).build());

        owner = bearer(accessTokenFor(fx.gymA().owner()));
    }

    private void membership(User member, MembershipPlan plan, LocalDate start, LocalDate end, String amount) {
        memberMembershipRepository.save(MemberMembership.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(member.getId()).planId(plan.getId()).startDate(start).endDate(end).status(MembershipStatus.ACTIVE)
                .amount(new BigDecimal(amount)).build());
    }

    private void profile(User member, boolean consent) {
        memberProfileRepository.save(MemberProfile.builder().userId(member.getId()).gymId(member.getGymId())
                .branchId(member.getBranchId()).healthDataConsent(consent).build());
    }

    private void log(User member, LocalDate date, int steps, int sleepMinutes) {
        dailyRepository.save(DailyHealthLog.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .logDate(date).steps(steps).sleepMinutes(sleepMinutes).waterGlasses((short) 8).totalCaloriesBurned(200).build());
    }

    private MockHttpServletResponse download(String type, String format, String... params) throws Exception {
        MockHttpServletRequestBuilder request = get(REPORTS + type).param("format", format).header("Authorization", owner);
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse();
    }

    private static List<Row> rows(byte[] xlsx) throws Exception {
        try (ReadableWorkbook wb = new ReadableWorkbook(new ByteArrayInputStream(xlsx))) {
            return wb.getFirstSheet().read();
        }
    }

    private static Row rowOf(List<Row> rows, String firstCell) {
        return rows.stream().filter(r -> firstCell.equals(r.getCellText(0)) || firstCell.equals(r.getCellText(1))).findFirst()
                .orElseThrow(() -> new AssertionError("no row " + firstCell));
    }

    @Test
    @DisplayName("every report type comes as a valid XLSX (header, frozen row) and PDF (embedded fonts) with a meaningful name")
    void everyTypeAndFormat() throws Exception {
        for (String type : List.of("members", "renewals", "branch-summary", "activity")) {
            MockHttpServletResponse xlsx = download(type, "xlsx");
            assertThat(xlsx.getContentType()).isEqualTo(XLSX);
            assertThat(xlsx.getHeader("Content-Disposition"))
                    .startsWith("attachment; filename=\"pulseport-gym-" + fx.gymA().gym().getId() + "-" + type + "-")
                    .endsWith(".xlsx\"");
            List<Row> rows = rows(xlsx.getContentAsByteArray());
            assertThat(rows.get(0).getCellText(0)).as(type).isIn("Member code", "Branch code");
            assertThat(sheetXml(xlsx.getContentAsByteArray())).as("frozen header of " + type).contains("ySplit=\"1\"");

            MockHttpServletResponse pdf = download(type, "pdf");
            assertThat(pdf.getContentType()).isEqualTo("application/pdf");
            assertThat(pdf.getHeader("Content-Disposition")).endsWith(".pdf\"");
            byte[] bytes = pdf.getContentAsByteArray();
            assertThat(new String(bytes, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
            try (PDDocument document = Loader.loadPDF(bytes)) {
                List<PDFont> fonts = fonts(document);
                assertThat(fonts).as(type).isNotEmpty().allMatch(PDFont::isEmbedded);
                assertThat(fonts).extracting(PDFont::getName).allSatisfy(name -> assertThat(name).contains("NotoSans"));
            }
        }
    }

    @Test
    @DisplayName("members: today's list of the whole gym or one branch with typed cells; another gym's branch is 404")
    void members() throws Exception {
        List<Row> rows = rows(download("members", "xlsx").getContentAsByteArray());
        assertThat(rows).hasSize(1 + 6);
        Row row = rowOf(rows, HINDI_MEMBER);
        assertThat(row.getCellText(4)).isEqualTo(HINDI_BRANCH);
        assertThat(row.getCellText(6)).isEqualTo("Expiring"); // paid up for less than 7 days (D30)
        assertThat(row.getCell(8).getType()).isEqualTo(CellType.NUMBER);
        assertThat(row.getCellAsDate(8)).hasValueSatisfying(d -> assertThat(d.toLocalDate()).isEqualTo(TODAY.plusDays(5)));
        assertThat(row.getCellAsNumber(9)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(5));

        Long branch2 = fx.gymA().branch2().branch().getId();
        List<Row> one = rows(download("members", "xlsx", "branchId", String.valueOf(branch2)).getContentAsByteArray());
        assertThat(one).hasSize(1 + 3);
        assertThat(one.subList(1, 4)).allSatisfy(r -> assertThat(r.getCellText(4)).isEqualTo(fx.gymA().branch2().branch().getName()));

        mockMvc.perform(get(REPORTS + "members").param("branchId", String.valueOf(fx.gymB().branch1().branch().getId()))
                        .header("Authorization", owner))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("gym B's owner never sees gym A's rows; branch admins and members are refused")
    void isolationAndRoles() throws Exception {
        String ownerB = bearer(accessTokenFor(fx.gymB().owner()));
        byte[] file = mockMvc.perform(get(REPORTS + "members").header("Authorization", ownerB))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        List<String> names = rows(file).stream().skip(1).map(r -> r.getCellText(1)).toList();
        assertThat(names).hasSize(6).doesNotContain(HINDI_MEMBER)
                .containsExactlyInAnyOrderElementsOf(fx.gymB().allUsers().stream().filter(u -> u.getRole() == Role.MEMBER)
                        .map(User::getFullName).toList());

        for (User user : List.of(fx.gymA().branch1().admin(), consenting)) {
            mockMvc.perform(get(REPORTS + "members").header("Authorization", bearer(accessTokenFor(user))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("renewals: default window today to 30 days ahead, any window up to 366 days")
    void renewals() throws Exception {
        List<Row> rows = rows(download("renewals", "xlsx").getContentAsByteArray());
        assertThat(rows).hasSize(2);
        assertThat(rows.get(1).getCellText(1)).isEqualTo(HINDI_MEMBER);
        assertThat(rows.get(1).getCellAsDate(5)).hasValueSatisfying(d -> assertThat(d.toLocalDate()).isEqualTo(TODAY.plusDays(5)));

        List<Row> wide = rows(download("renewals", "xlsx", "from", TODAY.toString(), "to", TODAY.plusDays(60).toString())
                .getContentAsByteArray());
        assertThat(wide).hasSize(3);
    }

    @Test
    @DisplayName("branch summary: per-branch rows plus a total, recorded amounts as currency cells")
    void branchSummary() throws Exception {
        // Range covers the started memberships and the renewal due in 5 days
        List<Row> rows = rows(download("branch-summary", "xlsx", "from", TODAY.minusDays(29).toString(),
                "to", TODAY.plusDays(10).toString()).getContentAsByteArray());
        assertThat(rows).hasSize(1 + 2 + 1);
        Row branch1 = rowOf(rows, HINDI_BRANCH);
        assertThat(branch1.getCellAsNumber(3)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(3)); // active
        assertThat(branch1.getCellAsNumber(6)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(1)); // renewals due
        assertThat(branch1.getCellAsNumber(7)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(2)); // started
        assertThat(branch1.getCellAsNumber(8)).hasValueSatisfying(n -> assertThat(n).isEqualByComparingTo("3500"));
        assertThat(branch1.getCellAsNumber(9)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(1)); // consent only
        Row total = rowOf(rows, "All branches");
        assertThat(total.getCellAsNumber(3)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(6));
        assertThat(total.getCellAsNumber(8)).hasValueSatisfying(n -> assertThat(n).isEqualByComparingTo("3500"));
    }

    @Test
    @DisplayName("activity: aggregates and average sleep for consenting members only; no figures without consent")
    void activityRespectsConsent() throws Exception {
        List<Row> rows = rows(download("activity", "xlsx").getContentAsByteArray());
        assertThat(rows).hasSize(1 + 6);
        Row yes = rowOf(rows, HINDI_MEMBER);
        assertThat(yes.getCellText(3)).isEqualTo("Yes");
        assertThat(yes.getCellAsNumber(4)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(2));
        assertThat(yes.getCellAsNumber(5)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(5000));
        assertThat(yes.getCellAsNumber(6)).hasValueSatisfying(n -> assertThat(n).isEqualByComparingTo("7.5"));
        assertThat(yes.getCellAsNumber(8)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(1));
        assertThat(yes.getCellAsNumber(9)).hasValueSatisfying(n -> assertThat(n.intValue()).isEqualTo(45));

        Row no = rowOf(rows, withdrawn.getFullName());
        assertThat(no.getCellText(3)).isEqualTo("No");
        for (int c = 4; c <= 10; c++) {
            assertThat(no.getOptionalCell(c).map(cell -> cell.getText()).orElse("")).as("cell %d without consent", c).isEmpty();
        }
    }

    @Test
    @DisplayName("Devanagari names render in the PDF with the Devanagari font embedded (preview PNG for review)")
    void devanagariPdf() throws Exception {
        byte[] pdf = download("members", "pdf").getContentAsByteArray();
        Path dir = Path.of("target", "report-preview");
        Files.createDirectories(dir);
        Files.write(dir.resolve("members-report.pdf"), pdf);
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(fonts(document)).extracting(PDFont::getName)
                    .anySatisfy(name -> assertThat(name).contains("NotoSansDevanagari"));
            ImageIO.write(new PDFRenderer(document).renderImageWithDPI(0, 110), "png", dir.resolve("members-report.png").toFile());
        }
    }

    @Test
    @DisplayName("date range, format and type are validated before any file is written")
    void validation() throws Exception {
        mockMvc.perform(get(REPORTS + "activity").param("from", TODAY.toString()).param("to", TODAY.minusDays(1).toString())
                        .header("Authorization", owner))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("to"));
        mockMvc.perform(get(REPORTS + "renewals").param("from", TODAY.toString()).param("to", TODAY.plusDays(366).toString())
                        .header("Authorization", owner))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        mockMvc.perform(get(REPORTS + "renewals").param("from", TODAY.toString()).param("to", TODAY.plusDays(365).toString())
                        .header("Authorization", owner))
                .andExpect(status().isOk());
        mockMvc.perform(get(REPORTS + "members").param("format", "csv").header("Authorization", owner))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("format"));
        mockMvc.perform(get(REPORTS + "revenue").header("Authorization", owner))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("a report over the row cap is refused with a clear message")
    void rowCap() throws Exception {
        OwnerReportService target = AopTestUtils.getUltimateTargetObject(ownerReportService);
        target.maxXlsxRows = 5;
        try {
            mockMvc.perform(get(REPORTS + "members").header("Authorization", owner))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("at most 5")));
            mockMvc.perform(get(REPORTS + "members").param("branchId", String.valueOf(fx.gymA().branch1().branch().getId()))
                    .header("Authorization", owner)).andExpect(status().isOk());
        } finally {
            target.maxXlsxRows = OwnerReportService.MAX_XLSX_ROWS;
        }
    }

    @Test
    @DisplayName("each download is audited with type, format and range")
    void audited() throws Exception {
        download("renewals", "pdf", "from", TODAY.toString(), "to", TODAY.plusDays(10).toString());
        List<AuditLog> audit = auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("GYM", fx.gymA().gym().getId());
        assertThat(audit).extracting(AuditLog::getAction).containsExactly("REPORT_DOWNLOADED");
        Map<String, Object> details = audit.get(0).getDetails();
        assertThat(details).containsEntry("type", "renewals").containsEntry("format", "PDF")
                .containsEntry("from", TODAY.toString()).containsEntry("to", TODAY.plusDays(10).toString());
        assertThat(audit.get(0).getGymId()).isEqualTo(fx.gymA().gym().getId());
    }

    /** XML of the first worksheet (FastExcel writes data descriptors, which ZipInputStream cannot read). */
    private static String sheetXml(byte[] xlsx) throws Exception {
        Path file = Files.createTempFile("report", ".xlsx");
        try {
            Files.write(file, xlsx);
            try (ZipFile zip = new ZipFile(file.toFile())) {
                return new String(zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static List<PDFont> fonts(PDDocument document) throws Exception {
        List<PDFont> fonts = new ArrayList<>();
        PDResources resources = document.getPage(0).getResources();
        for (COSName name : resources.getFontNames()) {
            fonts.add(resources.getFont(name));
        }
        return fonts;
    }
}
