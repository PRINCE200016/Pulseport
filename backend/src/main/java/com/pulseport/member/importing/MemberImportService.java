package com.pulseport.member.importing;

import com.pulseport.audit.Audited;
import com.pulseport.auth.SetPasswordService;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.CodeGenerator;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.Gender;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.member.dto.ImportResultDto;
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
 *   <li>Email is unique across PulsePort and phone within the gym, also between rows of the file.</li>
 *   <li>The gym's member limit applies: valid rows beyond it are rejected.</li>
 *   <li>Imported members have no usable password; they get a single-use set-password link by email
 *       after the import commits. Health-data consent is collected from the member later (D17).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MemberImportService {

    /** Stored instead of a password hash: never matches, so the member must use the set-password link. */
    static final String NO_PASSWORD = "!imported-no-password";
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
    private final MemberProfileRepository memberProfileRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final MemberMembershipRepository memberMembershipRepository;
    private final CodeGenerator codeGenerator;
    private final SetPasswordService setPasswordService;
    private final ImportErrorFiles errorFiles;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** A parsed row that passed validation. */
    record Candidate(int row, Map<String, String> raw, String fullName, String phone, String email, Gender gender,
                     LocalDate dateOfBirth, MembershipPlan plan, LocalDate start, LocalDate end, BigDecimal amount, String notes) {}

    /** A rejected row with its original values. */
    record Rejected(int row, Map<String, String> raw, String reason) {}

    /**
     * @param requestedBranchId the branch to import into; required for a Gym Owner, ignored for a
     *                          Branch Admin (always their own branch)
     */
    @Transactional(timeout = 120)
    @Audited(action = "MEMBERS_IMPORTED", targetType = "BRANCH", targetId = "#result.branchId()", gymId = "#result.gymId()",
            details = "{totalRows: #result.totalRows(), imported: #result.imported(), rejected: #result.rejected()}")
    public ImportResultDto importMembers(byte[] file, Long requestedBranchId) {
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : requestedBranchId;
        if (branchId == null) {
            throw fieldError("branchId", "Choose the branch to import into");
        }
        Branch branch = branchService.scopedBranch(branchId);
        if (branch.getStatus() != BranchStatus.ACTIVE) {
            throw fieldError("branchId", "Choose an active branch");
        }
        Gym gym = gymRepository.findByIdForUpdate(branch.getGymId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));

        List<Map<String, String>> rows = new ArrayList<>();
        List<Integer> rowNumbers = new ArrayList<>();
        Map<String, Integer> columns = readRows(file, rows, rowNumbers);

        Map<String, MembershipPlan> plans = assignablePlans(branch);
        List<Candidate> candidates = new ArrayList<>();
        List<Rejected> rejected = new ArrayList<>();
        Set<String> emailsInFile = new HashSet<>();
        Set<String> phonesInFile = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> raw = rows.get(i);
            int rowNumber = rowNumbers.get(i);
            try {
                Candidate candidate = validate(rowNumber, raw, plans, today);
                if (!emailsInFile.add(candidate.email())) {
                    throw new RowException("Duplicate email in the file");
                }
                if (!phonesInFile.add(candidate.phone())) {
                    throw new RowException("Duplicate phone in the file");
                }
                candidates.add(candidate);
            } catch (RowException e) {
                rejected.add(new Rejected(rowNumber, raw, e.getMessage()));
            }
        }

        // Against the database, in two queries
        Set<String> takenEmails = candidates.isEmpty() ? Set.of()
                : new HashSet<>(userRepository.findExistingEmails(candidates.stream().map(Candidate::email).toList()));
        Set<String> takenPhones = candidates.isEmpty() ? Set.of()
                : new HashSet<>(userRepository.findMemberPhonesOfGym(gym.getId(), candidates.stream().map(Candidate::phone).toList()));
        OptionalLong slots = gymPlanLimits.remainingMemberSlots(gym);
        long remaining = slots.isPresent() ? slots.getAsLong() : Long.MAX_VALUE;

        Instant now = Instant.now(clock);
        List<MemberImportEvents.Invite> invites = new ArrayList<>();
        int imported = 0;
        for (Candidate c : candidates) {
            if (takenEmails.contains(c.email())) {
                rejected.add(new Rejected(c.row(), c.raw(), "Email is already registered"));
                continue;
            }
            if (takenPhones.contains(c.phone())) {
                rejected.add(new Rejected(c.row(), c.raw(), "Phone already belongs to a member of this gym"));
                continue;
            }
            if (remaining <= 0) {
                rejected.add(new Rejected(c.row(), c.raw(), "Member limit of your plan reached"));
                continue;
            }
            User member = userRepository.save(User.builder()
                    .role(Role.MEMBER)
                    .gymId(gym.getId())
                    .branchId(branch.getId())
                    .userCode(codeGenerator.nextMemberCode(gym.getId(), gym.getGymCode()))
                    .fullName(c.fullName())
                    .email(c.email())
                    .phone(c.phone())
                    .passwordHash(NO_PASSWORD)
                    .status("ACTIVE")
                    .approvedBy(TenantContext.getUserId())
                    .approvedAt(now)
                    .createdAt(now)
                    .build());
            memberProfileRepository.save(MemberProfile.builder()
                    .userId(member.getId()).gymId(gym.getId()).branchId(branch.getId())
                    .gender(c.gender()).dateOfBirth(c.dateOfBirth()).createdAt(now).build());
            memberMembershipRepository.save(MemberMembership.builder()
                    .gymId(gym.getId()).branchId(branch.getId()).memberId(member.getId()).planId(c.plan().getId())
                    .startDate(c.start()).endDate(c.end()).status(MembershipStatus.ACTIVE)
                    .amount(c.amount()).notes(c.notes()).createdBy(TenantContext.getUserId()).createdAt(now).build());
            invites.add(new MemberImportEvents.Invite(member.getEmail(), member.getFullName(), member.getUserCode(),
                    setPasswordService.issue(member.getId())));
            imported++;
            remaining--;
        }
        if (!invites.isEmpty()) {
            events.publishEvent(new MemberImportEvents.MembersImported(gym.getName(), invites));
        }

        rejected.sort((a, b) -> Integer.compare(a.row(), b.row()));
        String errorFileId = rejected.isEmpty() ? null : errorFiles.put(gym.getId(), errorFile(columns, rejected));
        List<ImportResultDto.RowError> preview = rejected.stream().limit(PREVIEW_ERRORS)
                .map(r -> new ImportResultDto.RowError(r.row(), r.raw().get(ImportColumns.EMAIL), r.reason())).toList();
        return new ImportResultDto(gym.getId(), branch.getId(), rows.size(), imported, rejected.size(), errorFileId, preview);
    }

    /** The template: the import columns, and an instructions sheet with the rule of each column. */
    public byte[] template() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            Workbook workbook = new Workbook(out, "PulsePort", "1.0");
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
            throw new RowException("Full name must be 2 to 120 characters");
        }
        String phone = required(raw, ImportColumns.PHONE, "phone").replaceAll("[\\s-]", "");
        if (phone.startsWith("+91")) {
            phone = phone.substring(3);
        }
        if (!MOBILE.matcher(phone).matches()) {
            throw new RowException("Phone must be a 10-digit Indian mobile number");
        }
        String email = required(raw, ImportColumns.EMAIL, "email").toLowerCase(Locale.ROOT);
        if (email.length() > 160 || !EMAIL.matcher(email).matches()) {
            throw new RowException("Invalid email");
        }
        Gender gender = null;
        String genderText = optional(raw, ImportColumns.GENDER);
        if (genderText != null) {
            try {
                gender = Gender.valueOf(genderText.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new RowException("Gender must be MALE, FEMALE or OTHER");
            }
        }
        LocalDate dateOfBirth = date(raw, ImportColumns.DATE_OF_BIRTH, "date of birth");
        if (dateOfBirth != null && !dateOfBirth.isBefore(today)) {
            throw new RowException("Date of birth must be in the past");
        }
        String planName = required(raw, ImportColumns.MEMBERSHIP_PLAN, "membership plan");
        MembershipPlan plan = plans.get(planName.toLowerCase(Locale.ROOT));
        if (plan == null) {
            throw new RowException("Membership plan '" + planName + "' not found among the active plans of this branch");
        }
        LocalDate start = date(raw, ImportColumns.MEMBERSHIP_START, "membership start");
        if (start == null) {
            throw new RowException("Membership start is required");
        }
        if (start.isBefore(today.minusYears(MAX_YEARS_BACK)) || start.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new RowException("Membership start must be within the last 5 years and at most 400 days ahead");
        }
        LocalDate end = date(raw, ImportColumns.MEMBERSHIP_END, "membership end");
        if (end == null) {
            end = start.plusDays(plan.getDurationDays() - 1L);
        } else if (end.isBefore(start)) {
            throw new RowException("Membership end must not be before its start");
        }
        BigDecimal amount = null;
        String amountText = optional(raw, ImportColumns.AMOUNT_PAID);
        if (amountText != null) {
            try {
                amount = new BigDecimal(amountText.replace(",", ""));
            } catch (NumberFormatException e) {
                throw new RowException("Amount paid must be a number");
            }
            if (amount.signum() < 0 || amount.scale() > 2 || amount.precision() - amount.scale() > 8) {
                throw new RowException("Amount paid must be 0 or more, with at most 8 digits and 2 decimals");
            }
        }
        String notes = optional(raw, ImportColumns.NOTES);
        if (notes != null && notes.length() > 500) {
            throw new RowException("Notes must be at most 500 characters");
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
            Workbook workbook = new Workbook(out, "PulsePort", "1.0");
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
            throw new RowException(Character.toUpperCase(label.charAt(0)) + label.substring(1) + " is required");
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
            throw new RowException(Character.toUpperCase(label.charAt(0)) + label.substring(1) + " must be a date in YYYY-MM-DD format");
        }
    }

    private static BusinessException fieldError(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }

    /** A row-level validation failure; the row is rejected, the import continues. */
    static final class RowException extends RuntimeException {
        RowException(String message) {
            super(message, null, false, false);
        }
    }
}
