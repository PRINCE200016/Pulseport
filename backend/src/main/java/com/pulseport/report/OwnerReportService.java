package com.pulseport.report;

import com.pulseport.audit.Audited;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.member.MemberManagementService;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.member.dto.MemberListItemDto;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipService;
import com.pulseport.membership.MembershipState;
import com.pulseport.membership.dto.RenewalDueDto;
import com.pulseport.report.ReportSheet.Column;
import com.pulseport.report.ReportSheet.Heading;
import com.pulseport.report.ReportSheet.Kind;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Owner report downloads (M6.1, spec 9.6): members, renewals, branch-summary and activity as XLSX
 * or PDF, for the whole gym or one branch (only the Gym Owner; Branch Admins have no reports).
 *
 * <p>{@link #prepare} validates the filters, counts the rows against the cap and audits the download
 * before a byte is written, so every error still gets the JSON envelope. {@link #write} then pages
 * through the data ({@link #PAGE_SIZE} rows per query, each page in its own short read-only
 * transaction with the tenant filters) and streams the file.</p>
 *
 * <p>Member rows follow the member's current branch (D5). Health figures are aggregates only, sleep
 * only as an average (D14), and only for members who currently give health-data consent (D17).
 * Amounts are the membership amounts staff recorded; nothing is derived from plan prices.</p>
 */
@Service
@RequiredArgsConstructor
public class OwnerReportService {

    static final int MAX_RANGE_DAYS = 366;
    static final int PAGE_SIZE = 500;
    static final int DEFAULT_PAST_DAYS = 30;
    static final int DEFAULT_RENEWAL_DAYS = 30;
    static final int MAX_XLSX_ROWS = 50_000;
    static final int MAX_PDF_ROWS = 5_000;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final UserRepository userRepository;
    private final MemberManagementService memberManagementService;
    private final MembershipService membershipService;
    private final MemberMembershipRepository memberMembershipRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final DailyHealthLogRepository dailyHealthLogRepository;
    private final WorkoutLogRepository workoutLogRepository;
    private final PdfFonts pdfFonts;
    private final Clock clock;

    /** Row caps; instance fields so a test can lower them. */
    int maxXlsxRows = MAX_XLSX_ROWS;
    int maxPdfRows = MAX_PDF_ROWS;

    /**
     * A validated report request. {@code from}/{@code to} are null for the members report, which is
     * a snapshot of today.
     */
    public record ReportRequest(Long gymId, String gymCode, String gymName, ZoneId zone, ReportType type, ReportFormat format,
                                Long branchId, String branchCode, String branchName, LocalDate from, LocalDate to,
                                LocalDate today, long rows) {

        public String fileName() {
            String scope = branchCode != null ? branchCode : gymCode != null ? gymCode : "gym-" + gymId;
            String dates = from == null ? today.toString() : from + "-to-" + to;
            return ("pulseport-" + scope + "-" + type.slug() + "-" + dates + "." + format.extension()).toLowerCase(Locale.ROOT);
        }
    }

    @Transactional
    @Audited(action = "REPORT_DOWNLOADED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()",
            details = "{type: #result.type().slug(), format: #result.format().name(), branchId: #result.branchId(), "
                    + "from: #result.from()?.toString(), to: #result.to()?.toString(), rows: #result.rows()}")
    public ReportRequest prepare(ReportType type, ReportFormat format, LocalDate from, LocalDate to, Long branchId) {
        Gym gym = gymRepository.findById(TenantContext.getGymId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        ZoneId zone = ZoneId.of(gym.getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Branch branch = branchId == null ? null : branchService.scopedBranch(branchId);

        LocalDate[] range = type == ReportType.MEMBERS ? new LocalDate[] {null, null} : range(type, from, to, today);
        long rows = switch (type) {
            case MEMBERS, ACTIVITY -> memberPage(branchId, 0, 1).getTotalItems();
            case RENEWALS -> membershipService.renewalsDue(range[0], range[1], branchId, PageRequest.of(0, 1)).getTotalItems();
            case BRANCH_SUMMARY -> branch != null ? 1 : branchRepository.count() + 1;
        };
        int cap = format == ReportFormat.PDF ? maxPdfRows : maxXlsxRows;
        if (rows > cap) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, String.format(Locale.ENGLISH,
                    "This report has %,d rows; a %s report can have at most %,d. Choose one branch or a shorter date range%s.",
                    rows, format.name(), cap, format == ReportFormat.PDF ? ", or download XLSX" : ""));
        }
        return new ReportRequest(gym.getId(), gym.getGymCode(), gym.getName(), zone, type, format,
                branch == null ? null : branch.getId(), branch == null ? null : branch.getBranchCode(),
                branch == null ? null : branch.getName(), range[0], range[1], today, rows);
    }

    /** Streams the report to {@code out} (not closed here). */
    public void write(ReportRequest request, OutputStream out) throws IOException {
        List<Column> columns = columns(request.type());
        try (ReportSheet sheet = request.format() == ReportFormat.PDF
                ? new PdfReportSheet(out, pdfFonts, heading(request), columns)
                : new XlsxReportSheet(out, heading(request), columns)) {
            switch (request.type()) {
                case MEMBERS -> members(request, sheet);
                case RENEWALS -> renewals(request, sheet);
                case BRANCH_SUMMARY -> branchSummary(request, sheet);
                case ACTIVITY -> activity(request, sheet);
            }
        }
    }

    /** Defaults: renewals today to 30 days ahead, others the last 30 days; at most 366 days. */
    static LocalDate[] range(ReportType type, LocalDate from, LocalDate to, LocalDate today) {
        if (type == ReportType.RENEWALS) {
            from = from != null ? from : to != null ? to.minusDays(DEFAULT_RENEWAL_DAYS) : today;
            to = to != null ? to : from.plusDays(DEFAULT_RENEWAL_DAYS);
        } else {
            to = to != null ? to : from != null ? min(from.plusDays(DEFAULT_PAST_DAYS - 1L), today) : today;
            from = from != null ? from : to.minusDays(DEFAULT_PAST_DAYS - 1L);
        }
        if (from.isAfter(to)) {
            throw rangeError("to", "The end date must be on or after the start date");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
            throw rangeError("to", "Choose a range of at most " + MAX_RANGE_DAYS + " days");
        }
        return new LocalDate[] {from, to};
    }

    // ---- columns and rows per report -------------------------------------------------------------

    static List<Column> columns(ReportType type) {
        return switch (type) {
            case MEMBERS -> List.of(text("Member code", 16), text("Name", 24), text("Phone", 14), text("Email", 28),
                    text("Branch", 18), text("Account", 10), text("Membership", 11), text("Current plan", 18),
                    date("Paid until"), integer("Days left", 9), date("Approved on"), date("Registered on"));
            case RENEWALS -> List.of(text("Member code", 16), text("Name", 24), text("Phone", 14), text("Branch", 18),
                    text("Plan", 18), date("Paid until"), integer("Days left", 9));
            case BRANCH_SUMMARY -> List.of(text("Branch code", 14), text("Branch", 22), text("Status", 10),
                    integer("Active members", 10), integer("Pending approvals", 10), integer("New members", 10),
                    integer("Renewals due", 10), integer("Memberships started", 12),
                    new Column("Amount recorded", Kind.MONEY, 14), integer("Members who logged", 11));
            case ACTIVITY -> List.of(text("Member code", 16), text("Name", 24), text("Branch", 18),
                    text("Health consent", 9), integer("Days logged", 9), integer("Avg steps", 9),
                    new Column("Avg sleep (h)", Kind.DECIMAL, 9), new Column("Avg water (glasses)", Kind.DECIMAL, 10),
                    integer("Workouts", 9), integer("Workout minutes", 10), integer("Calories (est.)", 10));
        };
    }

    private void members(ReportRequest r, ReportSheet sheet) throws IOException {
        int written = 0;
        for (int page = 0; ; page++) {
            PageResponse<MemberListItemDto> members = memberPage(r.branchId(), page, PAGE_SIZE);
            for (MemberListItemDto m : members.getItems()) {
                sheet.row(Arrays.asList(m.memberCode(), m.fullName(), m.phone(), m.email(), m.branchName(), label(m.status()),
                        m.membershipState() == null ? null : label(m.membershipState().name()), m.currentPlanName(),
                        m.paidUntil(), m.daysLeft(), localDate(m.approvedAt(), r.zone()), localDate(m.createdAt(), r.zone())));
                if (++written >= maxXlsxRows) {
                    return;
                }
            }
            if (page + 1 >= members.getTotalPages()) {
                return;
            }
        }
    }

    private void renewals(ReportRequest r, ReportSheet sheet) throws IOException {
        int written = 0;
        for (int page = 0; ; page++) {
            PageResponse<RenewalDueDto> due = membershipService.renewalsDue(r.from(), r.to(), r.branchId(),
                    PageRequest.of(page, PAGE_SIZE));
            for (RenewalDueDto d : due.getItems()) {
                sheet.row(Arrays.asList(d.memberCode(), d.fullName(), d.phone(), d.branchName(), d.planName(), d.endDate(),
                        d.daysLeft()));
                if (++written >= maxXlsxRows) {
                    return;
                }
            }
            if (page + 1 >= due.getTotalPages()) {
                return;
            }
        }
    }

    private void branchSummary(ReportRequest r, ReportSheet sheet) throws IOException {
        List<Branch> branches = r.branchId() != null
                ? branchRepository.findAllById(List.of(r.branchId())) : branchRepository.findAll(Sort.by("id"));
        for (Branch b : branches) {
            sheet.row(summaryRow(r, b.getId(), b.getBranchCode(), b.getName(), label(b.getStatus().name())));
        }
        if (r.branchId() == null) {
            sheet.row(summaryRow(r, null, null, "All branches", null));
        }
    }

    private List<Object> summaryRow(ReportRequest r, Long branchId, String code, String name, String status) {
        Instant fromInstant = r.from().atStartOfDay(r.zone()).toInstant();
        Instant toInstant = r.to().plusDays(1).atStartOfDay(r.zone()).toInstant();
        Object[] started = memberMembershipRepository.sumStarted(r.from(), r.to(), branchId).get(0);
        BigDecimal amount = started[1] == null ? BigDecimal.ZERO : (BigDecimal) started[1];
        return Arrays.asList(code, name, status,
                userRepository.countMembers("ACTIVE", branchId),
                userRepository.countMembers("PENDING", branchId),
                userRepository.countMembersApprovedBetween(fromInstant, toInstant, branchId),
                memberMembershipRepository.countRenewalsDue(r.from(), r.to(), branchId),
                ((Number) started[0]).longValue(),
                amount,
                dailyHealthLogRepository.countConsentingMembersWhoLogged(r.from(), r.to(), branchId));
    }

    private void activity(ReportRequest r, ReportSheet sheet) throws IOException {
        int written = 0;
        for (int page = 0; ; page++) {
            PageResponse<MemberListItemDto> members = memberPage(r.branchId(), page, PAGE_SIZE);
            List<Long> ids = members.getItems().stream().map(MemberListItemDto::id).toList();
            Set<Long> consenting = memberProfileRepository.findAllById(ids).stream()
                    .filter(p -> Boolean.TRUE.equals(p.getHealthDataConsent())).map(MemberProfile::getUserId)
                    .collect(Collectors.toSet());
            Map<Long, Object[]> logs = consenting.isEmpty() ? Map.of()
                    : byMember(dailyHealthLogRepository.summarizeByMember(consenting, r.from(), r.to()));
            Map<Long, Object[]> workouts = consenting.isEmpty() ? Map.of()
                    : byMember(workoutLogRepository.summarizeByMember(consenting, r.from(), r.to()));
            for (MemberListItemDto m : members.getItems()) {
                List<Object> row = new ArrayList<>(Arrays.asList(m.memberCode(), m.fullName(), m.branchName()));
                if (consenting.contains(m.id())) {
                    Object[] l = logs.get(m.id());
                    Object[] w = workouts.get(m.id());
                    row.addAll(Arrays.asList("Yes",
                            l == null ? 0L : ((Number) l[1]).longValue(),
                            l == null ? null : round(l[2], 0),
                            l == null || l[3] == null ? null : round(((Number) l[3]).doubleValue() / 60, 1),
                            l == null ? null : round(l[4], 1),
                            w == null ? 0L : ((Number) w[1]).longValue(),
                            w == null ? 0L : ((Number) w[2]).longValue(),
                            l == null || l[5] == null ? 0L : ((Number) l[5]).longValue()));
                } else {
                    // No consent (D17): no health figures at all, not even zeros
                    row.addAll(Arrays.asList("No", null, null, null, null, null, null, null));
                }
                sheet.row(row);
                if (++written >= maxXlsxRows) {
                    return;
                }
            }
            if (page + 1 >= members.getTotalPages()) {
                return;
            }
        }
    }

    // ---- helpers -----------------------------------------------------------------------------------

    /** ACTIVE and INACTIVE members of the scope, by id (the staff member list rules, D5). */
    private PageResponse<MemberListItemDto> memberPage(Long branchId, int page, int size) {
        return memberManagementService.list(null, branchId, (MembershipState) null, null, PageRequest.of(page, size, Sort.by("id")));
    }

    private Heading heading(ReportRequest r) {
        List<String> details = new ArrayList<>();
        details.add("Branch: " + (r.branchName() != null ? r.branchName() + " (" + r.branchCode() + ")" : "All branches"));
        details.add(r.from() == null ? "As of " + r.today() : "Dates: " + r.from() + " to " + r.to());
        if (r.type() == ReportType.ACTIVITY) {
            details.add("Health figures only for members who give health-data consent; sleep as an average only.");
        }
        if (r.type() == ReportType.BRANCH_SUMMARY) {
            details.add("Active and pending members are counts for today; amounts are as recorded on memberships.");
        }
        details.add("Generated " + STAMP.format(ZonedDateTime.now(clock.withZone(r.zone()))) + " (" + r.zone() + ")");
        String gym = r.gymName() + (r.gymCode() != null ? " (" + r.gymCode() + ")" : "");
        return new Heading(gym, r.type().title(), details);
    }

    private static Map<Long, Object[]> byMember(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(row -> ((Number) row[0]).longValue(), Function.identity()));
    }

    private static BigDecimal round(Object value, int scale) {
        return value == null ? null : BigDecimal.valueOf(((Number) value).doubleValue()).setScale(scale, RoundingMode.HALF_UP);
    }

    private static LocalDate localDate(Instant instant, ZoneId zone) {
        return instant == null ? null : LocalDate.ofInstant(instant, zone);
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    /** ACTIVE → Active, for display in the files. */
    private static String label(String code) {
        return code == null || code.isEmpty() ? code : code.charAt(0) + code.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static Column text(String title, double width) {
        return new Column(title, Kind.TEXT, width);
    }

    private static Column integer(String title, double width) {
        return new Column(title, Kind.INTEGER, width);
    }

    private static Column date(String title) {
        return new Column(title, Kind.DATE, 12);
    }

    private static BusinessException rangeError(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
