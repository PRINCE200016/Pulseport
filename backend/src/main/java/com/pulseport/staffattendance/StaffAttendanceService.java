package com.pulseport.staffattendance;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.platform.PlanFeature;
import com.pulseport.report.ReportSheet.Column;
import com.pulseport.report.ReportSheet.Heading;
import com.pulseport.report.ReportSheet.Kind;
import com.pulseport.report.XlsxReportSheet;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import com.pulseport.staffattendance.StaffAttendance.Status;
import com.pulseport.staffattendance.dto.StaffDtos.PayrollDto;
import com.pulseport.staffattendance.dto.StaffDtos.PayrollRow;
import com.pulseport.staffattendance.dto.StaffDtos.StaffDayDto;
import com.pulseport.staffattendance.dto.StaffDtos.StaffDayRequest;
import com.pulseport.staffattendance.dto.StaffDtos.StaffMemberDto;
import com.pulseport.staffattendance.dto.StaffDtos.StaffMemberRequest;
import com.pulseport.staffattendance.dto.StaffDtos.StaffMonthDto;
import com.pulseport.training.Trainer;
import com.pulseport.training.TrainerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Staff records, daily attendance and the monthly payroll summary (M7.9, feature STAFF_ATTENDANCE,
 * D53). The Gym Owner adds staff, sets salaries and sees payroll; both staff roles record days
 * within their scope (a Branch Admin: own branch, never their own record). Out of scope is 404.
 */
@Service
@RequiredArgsConstructor
public class StaffAttendanceService {

    /** Days can be recorded back to the first day of the previous month. */
    static final int EDITABLE_MONTHS_BACK = 1;

    private final StaffMemberRepository staffRepository;
    private final StaffAttendanceRepository attendanceRepository;
    private final TrainerRepository trainerRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    /** A validated payroll export: the rows and the file name; written by {@link #writeExport}. */
    public record PayrollExport(Long gymId, String gymName, String fileName, String branchName, PayrollDto payroll, int rows) {}

    // ── staff records ──────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<StaffMemberDto> list(Long branchId) {
        requireFeature();
        List<StaffMember> rows = staffRepository.findForStaff(scopeBranch(branchId));
        LocalDate today = today(zone());
        Map<Long, StaffAttendance> todays = rows.isEmpty() ? Map.of()
                : attendanceRepository.findForStaffBetween(rows.stream().map(StaffMember::getId).toList(), today, today).stream()
                .collect(Collectors.toMap(StaffAttendance::getStaffId, a -> a, (a, b) -> a));
        Map<Long, String> branches = branchNames(rows.stream().map(StaffMember::getBranchId).toList());
        return rows.stream().map(s -> toDto(s, branches.get(s.getBranchId()), todays.get(s.getId()))).toList();
    }

    @Transactional
    @Audited(action = "STAFF_MEMBER_CREATED", targetType = "STAFF_MEMBER", targetId = "#result.id()",
            details = "{name: #result.name(), staffType: #result.staffType()}")
    public StaffMemberDto create(StaffMemberRequest request) {
        requireFeature();
        if (request.branchId() == null) throw invalid("branchId", "Choose a branch");
        Branch branch = branchService.scopedBranch(request.branchId());
        StaffMember staff = StaffMember.builder().gymId(branch.getGymId()).branchId(branch.getId()).createdAt(Instant.now(clock)).build();
        StaffMember saved = staffRepository.save(apply(staff, request));
        return toDto(saved, branch.getName(), null);
    }

    @Transactional
    @Audited(action = "STAFF_MEMBER_UPDATED", targetType = "STAFF_MEMBER", targetId = "#id",
            details = "{name: #result.name(), monthlySalary: #result.monthlySalary(), active: #result.active()}")
    public StaffMemberDto update(Long id, StaffMemberRequest request) {
        requireFeature();
        StaffMember staff = scoped(id);
        if (request.branchId() != null && !request.branchId().equals(staff.getBranchId())) {
            throw invalid("branchId", "A staff member's branch cannot be changed");
        }
        apply(staff, request);
        return toDto(staff, branchNames(List.of(staff.getBranchId())).get(staff.getBranchId()), null);
    }

    // ── days ───────────────────────────────────────────────────────────────────────

    /** Records the check-in time now for today. */
    @Transactional
    @Audited(action = "STAFF_CHECKED_IN", targetType = "STAFF_MEMBER", targetId = "#id", details = "{date: #result.date().toString()}")
    public StaffDayDto checkIn(Long id) {
        requireFeature();
        StaffMember staff = recordable(id);
        LocalDate today = today(zone());
        if (attendanceRepository.findByStaffIdAndWorkDate(staff.getId(), today).isPresent()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Today is already recorded; edit the day instead");
        }
        StaffAttendance saved = attendanceRepository.save(StaffAttendance.builder().gymId(staff.getGymId()).branchId(staff.getBranchId())
                .staffId(staff.getId()).workDate(today).status(Status.PRESENT).checkIn(Instant.now(clock))
                .recordedBy(TenantContext.getUserId()).createdAt(Instant.now(clock)).build());
        return toDto(saved);
    }

    /** Records the check-out time now on today's check-in. */
    @Transactional
    @Audited(action = "STAFF_CHECKED_OUT", targetType = "STAFF_MEMBER", targetId = "#id", details = "{date: #result.date().toString()}")
    public StaffDayDto checkOut(Long id) {
        requireFeature();
        StaffMember staff = recordable(id);
        StaffAttendance day = attendanceRepository.findByStaffIdAndWorkDate(staff.getId(), today(zone()))
                .filter(a -> a.getCheckIn() != null && a.getCheckOut() == null)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Check in first; one check-out per day"));
        day.setCheckOut(Instant.now(clock));
        day.setRecordedBy(TenantContext.getUserId());
        return toDto(day);
    }

    /** Sets a day: present or half day with optional times, or leave (times cleared). */
    @Transactional
    @Audited(action = "STAFF_DAY_RECORDED", targetType = "STAFF_MEMBER", targetId = "#id",
            details = "{date: #date.toString(), status: #result.status()}")
    public StaffDayDto setDay(Long id, LocalDate date, StaffDayRequest request) {
        requireFeature();
        StaffMember staff = recordable(id);
        ZoneId zone = zone();
        checkEditable(date, today(zone));
        Status status = Status.valueOf(request.status());
        boolean timed = status == Status.PRESENT || status == Status.HALF_DAY;
        LocalTime in = timed ? request.checkIn() : null;
        LocalTime out = timed ? request.checkOut() : null;
        if (out != null && in == null) throw invalid("checkIn", "Enter the check-in time");
        if (out != null && out.isBefore(in)) throw invalid("checkOut", "Check-out must be after check-in");
        StaffAttendance day = attendanceRepository.findByStaffIdAndWorkDate(staff.getId(), date)
                .orElseGet(() -> StaffAttendance.builder().gymId(staff.getGymId()).branchId(staff.getBranchId()).staffId(staff.getId())
                        .workDate(date).createdAt(Instant.now(clock)).build());
        day.setStatus(status);
        day.setCheckIn(in == null ? null : date.atTime(in).atZone(zone).toInstant());
        day.setCheckOut(out == null ? null : date.atTime(out).atZone(zone).toInstant());
        day.setNote(request.note() == null || request.note().isBlank() ? null : request.note().trim());
        day.setRecordedBy(TenantContext.getUserId());
        return toDto(attendanceRepository.save(day));
    }

    @Transactional
    @Audited(action = "STAFF_DAY_CLEARED", targetType = "STAFF_MEMBER", targetId = "#id", details = "{date: #date.toString()}")
    public void clearDay(Long id, LocalDate date) {
        requireFeature();
        StaffMember staff = recordable(id);
        checkEditable(date, today(zone()));
        attendanceRepository.findByStaffIdAndWorkDate(staff.getId(), date).ifPresent(attendanceRepository::delete);
    }

    /** A staff member's days in the month with the month summary (salary null for a Branch Admin). */
    @Transactional(readOnly = true)
    public StaffMonthDto month(Long id, YearMonth month) {
        requireFeature();
        StaffMember staff = scoped(id);
        LocalDate today = today(zone());
        YearMonth m = month == null ? YearMonth.from(today) : month;
        List<StaffAttendance> days = attendanceRepository.findByStaffIdAndWorkDateBetweenOrderByWorkDateAsc(staff.getId(), m.atDay(1),
                m.atEndOfMonth());
        String branchName = branchNames(List.of(staff.getBranchId())).get(staff.getBranchId());
        StaffAttendance todays = attendanceRepository.findByStaffIdAndWorkDate(staff.getId(), today).orElse(null);
        PayrollRow summary = Payroll.row(staff, branchName, m, today, days);
        if (!isOwner()) summary = withoutSalary(summary);
        return new StaffMonthDto(m.toString(), toDto(staff, branchName, todays), days.stream().map(StaffAttendanceService::toDto).toList(),
                summary);
    }

    // ── payroll ────────────────────────────────────────────────────────────────────

    /** The month's payroll: active staff plus inactive staff with days recorded in the month. */
    @Transactional(readOnly = true)
    public PayrollDto payroll(YearMonth month, Long branchId) {
        requireFeature();
        LocalDate today = today(zone());
        YearMonth m = month == null ? YearMonth.from(today) : month;
        List<StaffMember> staff = staffRepository.findForStaff(scopeBranch(branchId));
        Map<Long, List<StaffAttendance>> days = staff.isEmpty() ? Map.of()
                : attendanceRepository.findForStaffBetween(staff.stream().map(StaffMember::getId).toList(), m.atDay(1), m.atEndOfMonth())
                .stream().collect(Collectors.groupingBy(StaffAttendance::getStaffId));
        Map<Long, String> branches = branchNames(staff.stream().map(StaffMember::getBranchId).toList());
        List<PayrollRow> rows = staff.stream()
                .filter(s -> Boolean.TRUE.equals(s.getActive()) || days.containsKey(s.getId()))
                .map(s -> Payroll.row(s, branches.get(s.getBranchId()), m, today, days.getOrDefault(s.getId(), List.of())))
                .sorted(Comparator.comparing(PayrollRow::branchName, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PayrollRow::name))
                .toList();
        return new PayrollDto(m.toString(), rows, rows.stream().map(PayrollRow::monthlySalary).reduce(BigDecimal.ZERO, BigDecimal::add),
                rows.stream().map(PayrollRow::salaryDue).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Validates and audits a payroll download before a byte is written. */
    @Transactional
    @Audited(action = "STAFF_PAYROLL_EXPORTED", targetType = "GYM", targetId = "#result.gymId()", gymId = "#result.gymId()",
            details = "{month: #result.payroll().month(), rows: #result.rows()}")
    public PayrollExport prepareExport(YearMonth month, Long branchId) {
        PayrollDto payroll = payroll(month, branchId);
        Gym gym = gymRepository.findById(TenantContext.getGymId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        Branch branch = branchId == null ? null : branchService.scopedBranch(branchId);
        String scope = branch != null ? branch.getBranchCode() : gym.getGymCode() != null ? gym.getGymCode() : "gym-" + gym.getId();
        String fileName = ("pulseport-" + scope + "-staff-payroll-" + payroll.month() + ".xlsx").toLowerCase(Locale.ROOT);
        return new PayrollExport(gym.getId(), gym.getName(), fileName, branch == null ? null : branch.getName(), payroll,
                payroll.staff().size());
    }

    public void writeExport(PayrollExport export, OutputStream out) throws IOException {
        List<Column> columns = List.of(new Column("Name", Kind.TEXT, 24), new Column("Type", Kind.TEXT, 14),
                new Column("Branch", Kind.TEXT, 18), new Column("Monthly salary", Kind.MONEY, 14), new Column("Days counted", Kind.INTEGER, 9),
                new Column("Present", Kind.INTEGER, 9), new Column("Half days", Kind.INTEGER, 9), new Column("Paid leave", Kind.INTEGER, 9),
                new Column("Unpaid leave", Kind.INTEGER, 9), new Column("Weekly offs", Kind.INTEGER, 9), new Column("Not marked", Kind.INTEGER, 9),
                new Column("Payable days", Kind.DECIMAL, 10), new Column("Hours", Kind.DECIMAL, 9), new Column("Salary due", Kind.MONEY, 14));
        PayrollDto p = export.payroll();
        Heading heading = new Heading(export.gymName(), "Staff payroll " + p.month(), List.of(
                "Branch: " + (export.branchName() != null ? export.branchName() : "All branches"),
                "Payable days = present + paid leave + half days / 2 + weekly offs with no record; counted up to today in the current month.",
                "Salary due = monthly salary x payable days / days in the month."));
        try (XlsxReportSheet sheet = new XlsxReportSheet(out, heading, columns)) {
            for (PayrollRow r : p.staff()) {
                sheet.row(Arrays.asList(r.name(), label(r.staffType()), r.branchName(), r.monthlySalary(), r.countedDays(), r.present(),
                        r.halfDays(), r.paidLeave(), r.unpaidLeave(), r.weeklyOffs(), r.unmarked(), r.payableDays(), r.hours(), r.salaryDue()));
            }
            sheet.row(Arrays.asList("Total", null, null, p.totalSalary(), null, null, null, null, null, null, null, null, null, p.totalDue()));
        }
    }

    // ── helpers ────────────────────────────────────────────────────────────────────

    private StaffMember apply(StaffMember s, StaffMemberRequest r) {
        StaffMember.Type type = StaffMember.Type.valueOf(r.staffType());
        Long userId = type == StaffMember.Type.BRANCH_ADMIN ? r.userId() : null;
        Long trainerId = type == StaffMember.Type.TRAINER ? r.trainerId() : null;
        if (userId != null && !userId.equals(s.getUserId())) {
            User admin = userRepository.findById(userId).orElse(null);
            if (admin == null || admin.getRole() != Role.BRANCH_ADMIN || !s.getGymId().equals(admin.getGymId())
                    || !s.getBranchId().equals(admin.getBranchId())) {
                throw invalid("userId", "Choose a branch admin of this branch");
            }
            if (staffRepository.existsByUserId(userId)) {
                throw new BusinessException(ErrorCode.DUPLICATE, "This branch admin already has a staff record");
            }
        }
        if (trainerId != null && !trainerId.equals(s.getTrainerId())) {
            Trainer trainer = trainerRepository.findById(trainerId).orElse(null);
            if (trainer == null || !s.getGymId().equals(trainer.getGymId()) || !s.getBranchId().equals(trainer.getBranchId())) {
                throw invalid("trainerId", "Choose a trainer of this branch");
            }
            if (staffRepository.existsByTrainerId(trainerId)) {
                throw new BusinessException(ErrorCode.DUPLICATE, "This trainer already has a staff record");
            }
        }
        s.setStaffType(type);
        s.setUserId(userId);
        s.setTrainerId(trainerId);
        s.setName(r.name().trim());
        s.setPhone(r.phone() == null || r.phone().isBlank() ? null : r.phone().trim());
        s.setMonthlySalary(r.monthlySalary());
        s.setWeeklyOff(r.weeklyOff() == null ? null : r.weeklyOff().shortValue());
        if (r.active() != null) s.setActive(r.active());
        return s;
    }

    private StaffMember scoped(Long id) {
        return tenantGuard.check(staffRepository.findById(id).orElse(null), StaffMember::getGymId, StaffMember::getBranchId);
    }

    /** In scope and active; a Branch Admin cannot record their own days. */
    private StaffMember recordable(Long id) {
        StaffMember staff = scoped(id);
        if (TenantContext.getRole() == Role.BRANCH_ADMIN && TenantContext.getUserId().equals(staff.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Your own attendance is recorded by the gym owner");
        }
        if (!Boolean.TRUE.equals(staff.getActive())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "This staff member is inactive");
        }
        return staff;
    }

    private static void checkEditable(LocalDate date, LocalDate today) {
        if (date.isAfter(today)) throw invalid("date", "A day in the future cannot be recorded");
        if (date.isBefore(YearMonth.from(today).minusMonths(EDITABLE_MONTHS_BACK).atDay(1))) {
            throw invalid("date", "Days can be recorded back to the start of last month");
        }
    }

    private StaffMemberDto toDto(StaffMember s, String branchName, StaffAttendance today) {
        return new StaffMemberDto(s.getId(), s.getBranchId(), branchName, s.getStaffType().name(), s.getUserId(), s.getTrainerId(),
                s.getName(), s.getPhone(), isOwner() ? s.getMonthlySalary() : null,
                s.getWeeklyOff() == null ? null : s.getWeeklyOff().intValue(), Boolean.TRUE.equals(s.getActive()),
                today == null ? null : today.getStatus().name(), today == null ? null : today.getCheckIn(),
                today == null ? null : today.getCheckOut());
    }

    private static StaffDayDto toDto(StaffAttendance a) {
        long seconds = Payroll.seconds(a);
        return new StaffDayDto(a.getStaffId(), a.getWorkDate(), a.getStatus().name(), a.getCheckIn(), a.getCheckOut(),
                seconds > 0 ? Payroll.hours(seconds) : null, a.getNote());
    }

    private static PayrollRow withoutSalary(PayrollRow r) {
        return new PayrollRow(r.staffId(), r.name(), r.staffType(), r.branchName(), r.active(), null, r.daysInMonth(), r.countedDays(),
                r.present(), r.halfDays(), r.paidLeave(), r.unpaidLeave(), r.weeklyOffs(), r.unmarked(), r.payableDays(), r.hours(), null);
    }

    private static boolean isOwner() {
        return TenantContext.getRole() == Role.GYM_OWNER;
    }

    private Long scopeBranch(Long branchId) {
        if (TenantContext.getRole() == Role.BRANCH_ADMIN) return TenantContext.getBranchId();
        if (branchId != null) branchService.scopedBranch(branchId);
        return branchId;
    }

    private ZoneId zone() {
        return ZoneId.of(gymRepository.findById(TenantContext.getGymId()).map(Gym::getTimezone).orElse("Asia/Kolkata"));
    }

    private LocalDate today(ZoneId zone) {
        return LocalDate.now(clock.withZone(zone));
    }

    private Map<Long, String> branchNames(Collection<Long> ids) {
        return branchRepository.findAllById(ids.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getName, (a, b) -> a));
    }

    private void requireFeature() {
        planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.STAFF_ATTENDANCE);
    }

    /** BRANCH_ADMIN → Branch admin. */
    private static String label(String code) {
        return code.charAt(0) + code.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
