package com.pulseport.member.importing;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PhoneNumbers;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.Gender;
import com.pulseport.member.MemberCreationService;
import com.pulseport.member.PhoneMatches;
import com.pulseport.member.dto.ImportCheckDto;
import com.pulseport.member.dto.ImportResultDto;
import com.pulseport.member.dto.PhoneMatchDto;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.report.SpreadsheetText;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Bulk import of existing members from the Appendix D spreadsheet (spec 4.8, M2.5).
 * <ul>
 *   <li>Every row is validated; valid rows become ACTIVE members of one branch with member codes
 *       (D16), a profile and a membership. Invalid rows are returned with a reason and in an error
 *       file (kept in memory for one hour).</li>
 *   <li>Email is unique across PulsePort, also between rows of the file. A phone another member of the gym or
 *       an earlier row uses is imported only with allowDuplicatePhones (D68); POST .../check lists them first.</li>
 *   <li>The gym's member limit applies: valid rows beyond it are rejected.</li>
 *   <li>Imported members have no usable password; they get a single-use set-password link by email
 *       after the import commits. Health-data consent is collected from the member later (D17).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MemberImportService {

    static final int PREVIEW_ERRORS = 100;
    static final int MAX_YEARS_BACK = 5;
    static final int MAX_DAYS_AHEAD = 400;
    /** Unpacked size and entry count far above any genuine 1000-row member list. */
    static final long MAX_UNCOMPRESSED_BYTES = 20L * 1024 * 1024;
    static final int MAX_ZIP_ENTRIES = 100;
    /** Physical rows read at most, including empty ones, before giving up. */
    static final int MAX_SCANNED_ROWS = 5000;
    private static final Pattern MOBILE = Pattern.compile(ValidationPatterns.INDIAN_MOBILE);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final GymRepository gymRepository;
    private final BranchService branchService;
    private final GymPlanLimits gymPlanLimits;
    private final UserRepository userRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final MemberMembershipRepository memberMembershipRepository;
    private final MemberCreationService memberCreationService;
    private final PhoneMatches phoneMatchFinder;
    private final ImportErrorFiles errorFiles;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** A parsed row that passed validation. */
    record Candidate(int row, Map<String, String> raw, String fullName, String phone, String email, Gender gender,
                     LocalDate dateOfBirth, MembershipPlan plan, LocalDate start, LocalDate end, BigDecimal amount, String notes) {}

    /** A rejected row with its original values. */
    record Rejected(int row, Map<String, String> raw, String reason, String field) {
        Rejected(int row, Map<String, String> raw, String reason) {
            this(row, raw, reason, null);
        }
    }

    /** A file read and checked against the file itself and the database; nothing saved. */
    private record Analysis(Map<String, Integer> columns, int totalRows, List<Candidate> candidates, List<Rejected> rejected,
                            Map<Integer, Integer> sameAsRow, Map<String, PhoneMatchDto> phoneMatches) {

        boolean duplicatePhone(Candidate c) {
            return sameAsRow.containsKey(c.row()) || phoneMatches.containsKey(c.phone());
        }
    }

    /**
     * @param requestedBranchId     the branch to import into; required for a Gym Owner, ignored for a
     *                              Branch Admin (always their own branch)
     * @param allowDuplicatePhones  import rows whose phone another member of the gym or an earlier row
     *                              uses (D68); otherwise they are rejected
     */
    @Transactional(timeout = 120)
    @Audited(action = "MEMBERS_IMPORTED", targetType = "BRANCH", targetId = "#result.branchId()", gymId = "#result.gymId()",
            details = "{totalRows: #result.totalRows(), imported: #result.imported(), rejected: #result.rejected(), "
                    + "allowDuplicatePhones: #allowDuplicatePhones}")
    public ImportResultDto importMembers(byte[] file, Long requestedBranchId, boolean allowDuplicatePhones) {
        Branch branch = importBranch(requestedBranchId);
        Gym gym = gymRepository.findByIdForUpdate(branch.getGymId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        Analysis analysis = analyse(file, branch, gym);
        List<Rejected> rejected = new ArrayList<>(analysis.rejected());
        OptionalLong slots = gymPlanLimits.remainingMemberSlots(gym);
        long remaining = slots.isPresent() ? slots.getAsLong() : Long.MAX_VALUE;

        Instant now = Instant.now(clock);
        List<MemberImportEvents.Invite> invites = new ArrayList<>();
        int imported = 0;
        for (Candidate c : analysis.candidates()) {
            if (!allowDuplicatePhones && analysis.sameAsRow().containsKey(c.row())) {
                rejected.add(new Rejected(c.row(), c.raw(), "Duplicate phone in the file"));
                continue;
            }
            if (!allowDuplicatePhones && analysis.phoneMatches().containsKey(c.phone())) {
                rejected.add(new Rejected(c.row(), c.raw(), "Phone already belongs to a member of this gym"));
                continue;
            }
            if (remaining <= 0) {
                rejected.add(new Rejected(c.row(), c.raw(), "Member limit of your plan reached"));
                continue;
            }
            User member = memberCreationService.createActive(gym, branch, c.fullName(), c.email(), c.phone(), c.gender(),
                    c.dateOfBirth(), now);
            memberMembershipRepository.save(MemberMembership.builder()
                    .gymId(gym.getId()).branchId(branch.getId()).memberId(member.getId()).planId(c.plan().getId())
                    .startDate(c.start()).endDate(c.end()).status(MembershipStatus.ACTIVE)
                    .amount(c.amount()).notes(c.notes()).createdBy(TenantContext.getUserId()).createdAt(now).build());
            invites.add(memberCreationService.invite(member));
            imported++;
            remaining--;
        }
        if (!invites.isEmpty()) {
            events.publishEvent(new MemberImportEvents.MembersImported(gym.getName(), invites));
        }

        rejected.sort((a, b) -> Integer.compare(a.row(), b.row()));
        String errorFileId = rejected.isEmpty() ? null : errorFiles.put(gym.getId(), errorFile(analysis.columns(), rejected));
        return new ImportResultDto(gym.getId(), branch.getId(), analysis.totalRows(), imported, rejected.size(), errorFileId,
                preview(rejected));
    }

    /** The same checks as the import, without saving anything (D68): which rows would fail, which phones repeat. */
    @Transactional(readOnly = true)
    public ImportCheckDto check(byte[] file, Long requestedBranchId) {
        Branch branch = importBranch(requestedBranchId);
        Gym gym = gymRepository.findById(branch.getGymId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        Analysis analysis = analyse(file, branch, gym);
        List<ImportCheckDto.PhoneWarning> warnings = analysis.candidates().stream()
                .filter(analysis::duplicatePhone)
                .map(c -> new ImportCheckDto.PhoneWarning(c.row(), c.email(), c.phone(), analysis.sameAsRow().get(c.row()),
                        analysis.phoneMatches().get(c.phone())))
                .toList();
        OptionalLong slots = gymPlanLimits.remainingMemberSlots(gym);
        List<Rejected> rejected = new ArrayList<>(analysis.rejected());
        rejected.sort((a, b) -> Integer.compare(a.row(), b.row()));
        String errorFileId = rejected.isEmpty() ? null : errorFiles.put(gym.getId(), errorFile(analysis.columns(), rejected));
        return new ImportCheckDto(branch.getId(), analysis.totalRows(), analysis.candidates().size(), rejected.size(),
                slots.isPresent() ? slots.getAsLong() : null, preview(rejected), warnings, ImportColumns.columns(), errorFileId);
    }

    private Branch importBranch(Long requestedBranchId) {
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : requestedBranchId;
        if (branchId == null) {
            throw fieldError("branchId", "Choose the branch to import into");
        }
        Branch branch = branchService.scopedBranch(branchId);
        if (branch.getStatus() != BranchStatus.ACTIVE) {
            throw fieldError("branchId", "Choose an active branch");
        }
        return branch;
    }

    /**
     * Validates every row, then checks emails (unique across PulsePort, rejected) and phones (shared ones
     * only noted: an earlier row of the file, or members of the gym) in two queries.
     */
    private Analysis analyse(byte[] file, Branch branch, Gym gym) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        List<Map<String, String>> rows = new ArrayList<>();
        List<Integer> rowNumbers = new ArrayList<>();
        Map<String, Integer> columns = readRows(file, rows, rowNumbers);

        Map<String, MembershipPlan> plans = assignablePlans(branch);
        List<Candidate> valid = new ArrayList<>();
        List<Rejected> rejected = new ArrayList<>();
        Set<String> emailsInFile = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> raw = rows.get(i);
            int rowNumber = rowNumbers.get(i);
            try {
                Candidate candidate = validate(rowNumber, raw, plans, today);
                if (!emailsInFile.add(candidate.email())) {
                    throw new RowException("Duplicate email in the file");
                }
                valid.add(candidate);
            } catch (RowException e) {
                rejected.add(new Rejected(rowNumber, raw, e.getMessage(), e.field));
            }
        }

        // Against the database, in two queries
        Set<String> takenEmails = valid.isEmpty() ? Set.of()
                : new HashSet<>(userRepository.findExistingEmails(valid.stream().map(Candidate::email).toList()));
        List<Candidate> candidates = new ArrayList<>();
        Map<String, Integer> firstRowOfPhone = new HashMap<>();
        Map<Integer, Integer> sameAsRow = new HashMap<>();
        for (Candidate c : valid) {
            if (takenEmails.contains(c.email())) {
                rejected.add(new Rejected(c.row(), c.raw(), "Email is already registered"));
                continue;
            }
            Integer first = firstRowOfPhone.putIfAbsent(c.phone(), c.row());
            if (first != null) {
                sameAsRow.put(c.row(), first);
            }
            candidates.add(c);
        }
        Map<String, PhoneMatchDto> phoneMatches = phoneMatchFinder.findAll(gym.getId(), firstRowOfPhone.keySet(), null);
        return new Analysis(columns, rows.size(), candidates, rejected, sameAsRow, phoneMatches);
    }

    private static List<ImportResultDto.RowError> preview(List<Rejected> rejected) {
        return rejected.stream().limit(PREVIEW_ERRORS)
                .map(r -> new ImportResultDto.RowError(r.row(), r.raw().get(ImportColumns.EMAIL), r.reason(), values(r.raw()),
                        r.field() == null ? List.of() : List.of(new ApiResponse.FieldErrorItem(r.field(), r.reason())))).toList();
    }

    /** The row's cells as read, by column key, in template order (D82). */
    private static Map<String, String> values(Map<String, String> raw) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String column : ImportColumns.ALL) values.put(column, raw.get(column));
        return values;
    }

    /** The template: the import columns, and an instructions sheet with the rule of each column. */
    public byte[] template() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            Workbook workbook = new Workbook(out, "SYNO", "1.0");
            Worksheet members = workbook.newWorksheet("Members");
            for (int c = 0; c < ImportColumns.ALL.size(); c++) {
                members.value(0, c, ImportColumns.ALL.get(c));
                members.style(0, c).bold().set();
                members.width(c, 20);
            }
            Worksheet help = workbook.newWorksheet("Instructions");
            help.value(0, 0, "Column");
            help.value(0, 1, "Rule");
            help.style(0, 0).bold().set();
            help.style(0, 1).bold().set();
            for (int c = 0; c < ImportColumns.ALL.size(); c++) {
                help.value(c + 1, 0, ImportColumns.ALL.get(c));
                help.value(c + 1, 1, ImportColumns.RULES.get(c));
            }
            help.value(ImportColumns.ALL.size() + 2, 0, "Fill one member per row on the Members sheet, starting at row 2. "
                    + "At most " + ImportColumns.MAX_ROWS + " rows and 2 MB per file.");
            help.width(0, 22);
            help.width(1, 70);
            workbook.finish();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Reads the first sheet: the header row decides the columns, empty rows are skipped. */
    private Map<String, Integer> readRows(byte[] file, List<Map<String, String>> rows, List<Integer> rowNumbers) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        requireReasonableSize(file);
        try (ReadableWorkbook workbook = new ReadableWorkbook(new ByteArrayInputStream(file));
             Stream<Row> stream = workbook.getFirstSheet().openStream()) {
            Iterator<Row> sheet = stream.iterator();
            if (!sheet.hasNext()) {
                throw fieldError("file", "The file is empty");
            }
            Row header = sheet.next();
            for (int c = 0; c < header.getCellCount(); c++) {
                String name = header.getCellText(c).trim().toLowerCase(Locale.ROOT);
                if (ImportColumns.ALL.contains(name) && !columns.containsKey(name)) {
                    columns.put(name, c);
                }
            }
            List<String> missing = ImportColumns.REQUIRED.stream().filter(c -> !columns.containsKey(c)).toList();
            if (!missing.isEmpty()) {
                throw fieldError("file", "Missing columns: " + String.join(", ", missing) + ". Use the import template.");
            }
            int scanned = 0;
            while (sheet.hasNext()) {
                Row row = sheet.next();
                if (++scanned > MAX_SCANNED_ROWS) {
                    throw fieldError("file", "The file has too many rows. Remove empty rows and split it into smaller files.");
                }
                Map<String, String> values = new LinkedHashMap<>();
                boolean empty = true;
                for (Map.Entry<String, Integer> column : columns.entrySet()) {
                    String value = cellText(row, column.getValue(), isDateColumn(column.getKey()));
                    values.put(column.getKey(), value);
                    empty &= value == null || value.isBlank();
                }
                if (empty) {
                    continue;
                }
                if (rows.size() == ImportColumns.MAX_ROWS) {
                    throw fieldError("file", "The file has more than " + ImportColumns.MAX_ROWS + " member rows. Split it into smaller files.");
                }
                rows.add(values);
                rowNumbers.add(row.getRowNum());
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BusinessException business) {
                throw business;
            }
            log.warn("Member import file could not be read: {}: {}", e.getClass().getSimpleName(), e.getMessage());
            throw fieldError("file", "This is not a readable .xlsx file. Use the import template.");
        }
        return columns;
    }

    private Candidate validate(int row, Map<String, String> raw, Map<String, MembershipPlan> plans, LocalDate today) {
        String fullName = required(raw, ImportColumns.FULL_NAME, "full name");
        if (fullName.length() < 2 || fullName.length() > 120) {
            throw new RowException(ImportColumns.FULL_NAME, "Full name must be 2 to 120 characters");
        }
        String phone = PhoneNumbers.normalize(required(raw, ImportColumns.PHONE, "phone"));
        if (!MOBILE.matcher(phone).matches()) {
            throw new RowException(ImportColumns.PHONE, "Phone must be a 10-digit Indian mobile number");
        }
        String email = required(raw, ImportColumns.EMAIL, "email").toLowerCase(Locale.ROOT);
        if (email.length() > 160 || !EMAIL.matcher(email).matches()) {
            throw new RowException(ImportColumns.EMAIL, "Invalid email");
        }
        Gender gender = null;
        String genderText = optional(raw, ImportColumns.GENDER);
        if (genderText != null) {
            try {
                gender = Gender.valueOf(genderText.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new RowException(ImportColumns.GENDER, "Gender must be MALE, FEMALE or OTHER");
            }
        }
        LocalDate dateOfBirth = date(raw, ImportColumns.DATE_OF_BIRTH, "date of birth");
        if (dateOfBirth != null && !dateOfBirth.isBefore(today)) {
            throw new RowException(ImportColumns.DATE_OF_BIRTH, "Date of birth must be in the past");
        }
        String planName = required(raw, ImportColumns.MEMBERSHIP_PLAN, "membership plan");
        MembershipPlan plan = plans.get(planName.toLowerCase(Locale.ROOT));
        if (plan == null) {
            throw new RowException(ImportColumns.MEMBERSHIP_PLAN, "Membership plan '" + planName + "' not found among the active plans of this branch");
        }
        LocalDate start = date(raw, ImportColumns.MEMBERSHIP_START, "membership start");
        if (start == null) {
            throw new RowException(ImportColumns.MEMBERSHIP_START, "Membership start is required");
        }
        if (start.isBefore(today.minusYears(MAX_YEARS_BACK)) || start.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new RowException(ImportColumns.MEMBERSHIP_START, "Membership start must be within the last 5 years and at most 400 days ahead");
        }
        LocalDate end = date(raw, ImportColumns.MEMBERSHIP_END, "membership end");
        if (end == null) {
            end = start.plusDays(plan.getDurationDays() - 1L);
        } else if (end.isBefore(start)) {
            throw new RowException(ImportColumns.MEMBERSHIP_END, "Membership end must not be before its start");
        }
        BigDecimal amount = null;
        String amountText = optional(raw, ImportColumns.AMOUNT_PAID);
        if (amountText != null) {
            try {
                amount = new BigDecimal(amountText.replace(",", ""));
            } catch (NumberFormatException e) {
                throw new RowException(ImportColumns.AMOUNT_PAID, "Amount paid must be a number");
            }
            if (amount.signum() < 0 || amount.scale() > 2 || amount.precision() - amount.scale() > 8) {
                throw new RowException(ImportColumns.AMOUNT_PAID, "Amount paid must be 0 or more, with at most 8 digits and 2 decimals");
            }
        }
        String notes = optional(raw, ImportColumns.NOTES);
        if (notes != null && notes.length() > 500) {
            throw new RowException(ImportColumns.NOTES, "Notes must be at most 500 characters");
        }
        return new Candidate(row, raw, fullName, phone, email, gender, dateOfBirth, plan, start, end, amount, notes);
    }

    /** Active plans of the gym valid at the branch, by lower-cased name. */
    private Map<String, MembershipPlan> assignablePlans(Branch branch) {
        Map<String, MembershipPlan> byName = new HashMap<>();
        for (MembershipPlan plan : membershipPlanRepository.findAll()) {
            boolean valid = Objects.equals(plan.getGymId(), branch.getGymId()) && Boolean.TRUE.equals(plan.getActive())
                    && (plan.getBranchId() == null || plan.getBranchId().equals(branch.getId()));
            if (valid) {
                // A branch plan wins over a gym-wide plan with the same name
                byName.merge(plan.getName().toLowerCase(Locale.ROOT), plan, (a, b) -> a.getBranchId() != null ? a : b);
            }
        }
        return byName;
    }

    private byte[] errorFile(Map<String, Integer> columns, List<Rejected> rejected) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            Workbook workbook = new Workbook(out, "SYNO", "1.0");
            Worksheet sheet = workbook.newWorksheet("Rejected rows");
            List<String> headers = new ArrayList<>(ImportColumns.ALL);
            headers.add("row");
            headers.add("error");
            for (int c = 0; c < headers.size(); c++) {
                sheet.value(0, c, headers.get(c));
                sheet.style(0, c).bold().set();
            }
            for (int r = 0; r < rejected.size(); r++) {
                Rejected row = rejected.get(r);
                for (int c = 0; c < ImportColumns.ALL.size(); c++) {
                    sheet.value(r + 1, c, SpreadsheetText.safe(row.raw().get(ImportColumns.ALL.get(c))));
                }
                sheet.value(r + 1, ImportColumns.ALL.size(), row.row());
                sheet.value(r + 1, ImportColumns.ALL.size() + 1, SpreadsheetText.safe(row.reason()));
            }
            workbook.finish();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /**
     * Rejects archives that expand far beyond a real member list (zip bombs) before the spreadsheet
     * parser decompresses them: counts the decompressed bytes of every entry, stopping at the limit.
     */
    private static void requireReasonableSize(byte[] file) {
        Path temp = null;
        try {
            // ZipFile reads through the central directory, so every valid .xlsx layout opens; the
            // decompressed bytes are still counted for real, so lying size headers do not help.
            temp = Files.createTempFile("pulseport-import-", ".xlsx");
            Files.write(temp, file);
            long total = 0;
            int entries = 0;
            byte[] buffer = new byte[8192];
            try (ZipFile zip = new ZipFile(temp.toFile())) {
                Enumeration<? extends ZipEntry> all = zip.entries();
                while (all.hasMoreElements()) {
                    ZipEntry entry = all.nextElement();
                    if (++entries > MAX_ZIP_ENTRIES) {
                        throw fieldError("file", "This is not a member import file. Use the import template.");
                    }
                    try (InputStream in = zip.getInputStream(entry)) {
                        int n;
                        while ((n = in.read(buffer)) > 0) {
                            total += n;
                            if (total > MAX_UNCOMPRESSED_BYTES) {
                                throw fieldError("file", "The file is too large once unpacked. Use the import template.");
                            }
                        }
                    }
                }
            }
            if (entries == 0) {
                throw fieldError("file", "This is not a readable .xlsx file. Use the import template.");
            }
        } catch (IOException e) {
            throw fieldError("file", "This is not a readable .xlsx file. Use the import template.");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // The OS cleans its temp directory; nothing else to do
                }
            }
        }
    }

    /** Text of a cell; numbers without trailing zeros, Excel dates in date columns as YYYY-MM-DD. */
    private static String cellText(Row row, Integer index, boolean dateColumn) {
        if (index == null || !row.hasCell(index)) {
            return null;
        }
        Cell cell = row.getCell(index);
        if (cell == null || cell.getType() == CellType.EMPTY) {
            return null;
        }
        if (cell.getType() == CellType.NUMBER) {
            if (dateColumn) {
                try {
                    return cell.asDate().toLocalDate().toString();
                } catch (RuntimeException e) {
                    return cell.getRawValue();
                }
            }
            return cell.asNumber().stripTrailingZeros().toPlainString();
        }
        String text = cell.getText();
        return text == null ? null : text.trim();
    }

    private static boolean isDateColumn(String column) {
        return column.equals(ImportColumns.DATE_OF_BIRTH) || column.equals(ImportColumns.MEMBERSHIP_START)
                || column.equals(ImportColumns.MEMBERSHIP_END);
    }

    private static String required(Map<String, String> raw, String column, String label) {
        String value = optional(raw, column);
        if (value == null) {
            throw new RowException(column, Character.toUpperCase(label.charAt(0)) + label.substring(1) + " is required");
        }
        return value;
    }

    private static String optional(Map<String, String> raw, String column) {
        String value = raw.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static LocalDate date(Map<String, String> raw, String column, String label) {
        String value = optional(raw, column);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new RowException(column, Character.toUpperCase(label.charAt(0)) + label.substring(1) + " must be a date in YYYY-MM-DD format");
        }
    }

    private static BusinessException fieldError(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }

    /** A row-level validation failure; the row is rejected, the import continues. */
    static final class RowException extends RuntimeException {
        /** The column at fault, or null for a row-level problem (D82). */
        final String field;

        RowException(String message) {
            this(null, message);
        }

        RowException(String field, String message) {
            super(message, null, false, false);
            this.field = field;
        }
    }
}
