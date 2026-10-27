package com.pulseport.attendance;

import com.pulseport.attendance.dto.AttendanceDto;
import com.pulseport.attendance.dto.CheckInRequest;
import com.pulseport.attendance.dto.MyAttendanceDto;
import com.pulseport.attendance.dto.PunchDtos;
import com.pulseport.attendance.dto.SelfCheckInDtos;
import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.member.CurrentMember;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.FreezeService;
import com.pulseport.membership.MemberCoverage;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Optional attendance (BR-13, spec 9.7/9.8). Staff endpoints work only for a branch with attendance
 * enabled, otherwise FORBIDDEN. A Branch Admin records and sees visits at their own branch; the Gym
 * Owner at any branch of the gym. Dates are in the gym's timezone.
 */
@Service
@RequiredArgsConstructor
public class AttendanceService {

    /** "Not coming" window of the summary and the list default (M7.13). */
    static final int NOT_COMING_DEFAULT_DAYS = 7;
    static final int NOT_COMING_LIMIT = 200;

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final MemberMembershipRepository memberMembershipRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final FreezeService freezeService;
    private final CurrentMember currentMember;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    /** Return value of check-in/out so the audit row gets the gym id; controllers send {@link #attendance()}. */
    public record Recorded(Long id, Long gymId, AttendanceDto attendance) {}

    @Transactional
    @Audited(action = "ATTENDANCE_CHECK_IN", targetType = "ATTENDANCE", targetId = "#result.id()", gymId = "#result.gymId()",
            details = "{memberId: #result.attendance().memberId(), branchId: #result.attendance().branchId()}")
    public Recorded checkIn(CheckInRequest request) {
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : request.branchId();
        if (request.branchId() != null && !request.branchId().equals(branchId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Branch not found");
        }
        Branch branch = enabledBranch(branchId);
        // The tenant filters limit the lookup to the gym, and for a Branch Admin to their own branch.
        String code = request.memberCode().trim().toUpperCase();
        User member = userRepository.findOne((root, query, cb) -> cb.and(cb.equal(root.get("userCode"), code),
                        cb.equal(root.get("role"), Role.MEMBER)))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "No member with this code"));
        if (!"ACTIVE".equals(member.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "This member is not active");
        }
        ZoneId zone = zone(branch.getGymId());
        refuseIfFrozen(member.getId(), LocalDate.now(clock.withZone(zone)));
        // An open visit (M7.13 rule) blocks a second check-in; a visit left open longer is closed by the daily job
        if (attendanceRepository.findFirstByMemberIdAndCheckOutAtIsNullAndCheckInAtAfterOrderByCheckInAtDesc(member.getId(),
                AttendanceRules.openSince(Instant.now(clock))).isPresent()) {
            throw new BusinessException(ErrorCode.DUPLICATE, "This member is already checked in");
        }
        Attendance saved = attendanceRepository.save(Attendance.builder().gymId(branch.getGymId()).branchId(branch.getId())
                .memberId(member.getId()).checkInAt(Instant.now(clock)).recordedBy(TenantContext.getUserId()).build());
        return new Recorded(saved.getId(), saved.getGymId(), dto(saved, member, branch, true));
    }

    @Transactional
    @Audited(action = "ATTENDANCE_CHECK_OUT", targetType = "ATTENDANCE", targetId = "#id", gymId = "#result.gymId()")
    public Recorded checkOut(Long id) {
        Attendance attendance = tenantGuard.check(attendanceRepository.findById(id).orElse(null), Attendance::getGymId,
                Attendance::getBranchId);
        Branch branch = enabledBranch(attendance.getBranchId());
        if (attendance.getCheckOutAt() != null) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "This visit is already checked out");
        }
        attendance.setCheckOutAt(Instant.now(clock));
        attendanceRepository.save(attendance);
        User member = userRepository.findById(attendance.getMemberId()).orElse(null);
        return new Recorded(attendance.getId(), attendance.getGymId(), dto(attendance, member, branch, true));
    }

    /**
     * Visits checked in on the date (default today). A Branch Admin gets their own branch; the owner
     * one branch, or every branch of the gym when branchId is omitted.
     */
    @Transactional(readOnly = true)
    public PageResponse<AttendanceDto> forDate(LocalDate date, Long branchId, Pageable pageable) {
        Long scopedBranchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : branchId;
        if (scopedBranchId != null) {
            enabledBranch(scopedBranchId);
        }
        ZoneId zone = zone(TenantContext.getGymId());
        LocalDate day = date != null ? date : LocalDate.now(clock.withZone(zone));
        Instant from = day.atStartOfDay(zone).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(zone).toInstant();
        Pageable sorted = newestFirst(pageable);
        Page<Attendance> page = scopedBranchId == null
                ? attendanceRepository.findByCheckInAtGreaterThanEqualAndCheckInAtLessThan(from, to, sorted)
                : attendanceRepository.findByBranchIdAndCheckInAtGreaterThanEqualAndCheckInAtLessThan(scopedBranchId, from, to, sorted);
        return toPage(page, true);
    }

    /** The member's own visits, newest first, and whether their branch records attendance now. */
    @Transactional(readOnly = true)
    public MyAttendanceDto mine(Pageable pageable) {
        User member = currentMember.user();
        boolean enabled = branchRepository.findById(member.getBranchId()).map(b -> Boolean.TRUE.equals(b.getAttendanceEnabled()))
                .orElse(false);
        return new MyAttendanceDto(enabled, toPage(attendanceRepository.findByMemberId(member.getId(), newestFirst(pageable)), false));
    }

    /**
     * A member checks in by scanning their branch's check-in QR (M7.3, feature SELF_CHECK_IN). The
     * branch must be of the member's gym, record attendance, and be covered by the member's current
     * membership (their own branch, or any branch with an all-branches plan). One visit a day (D62): a
     * scan while a visit is open, or after today's visit closed, returns that visit (alreadyCheckedIn).
     */
    @Transactional
    public SelfCheckInDtos.Result selfCheckIn(String token) {
        User member = currentMember.user();
        planFeatureGuard.require(member.getGymId(), PlanFeature.SELF_CHECK_IN);
        Branch branch = branchRepository.findByCheckinToken(token.trim())
                .filter(b -> b.getGymId().equals(member.getGymId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "This check-in code is not for your gym"));
        if (branch.getStatus() != BranchStatus.ACTIVE || !Boolean.TRUE.equals(branch.getAttendanceEnabled())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "This branch does not record visits right now");
        }
        ZoneId zone = zone(member.getGymId());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        MemberMembership current = MemberCoverage.of(memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId()),
                today).current();
        if (current == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Your membership is not active. Renew at the front desk to check in.");
        }
        refuseIfFrozen(member.getId(), today);
        boolean allBranches = membershipPlanRepository.findById(current.getPlanId())
                .map(p -> p.getAccessType() == AccessType.ALL_BRANCHES).orElse(false);
        if (!branch.getId().equals(member.getBranchId()) && !allBranches) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Your membership is for another branch");
        }
        String gymName = gymRepository.findById(member.getGymId()).map(Gym::getName).orElse(null);
        // D62: one visit a day. The scan returns the open visit, or today's closed one, and creates nothing new
        Attendance earlier = openVisit(member.getId());
        if (earlier == null) earlier = todayVisit(member.getId(), today, zone);
        if (earlier != null) {
            Long earlierBranch = earlier.getBranchId();
            String branchName = earlierBranch.equals(branch.getId()) ? branch.getName()
                    : branchRepository.findById(earlierBranch).map(Branch::getName).orElse(branch.getName());
            return new SelfCheckInDtos.Result(true, gymName, branchName, earlier.getCheckInAt());
        }
        Attendance saved = attendanceRepository.save(Attendance.builder().gymId(branch.getGymId()).branchId(branch.getId())
                .memberId(member.getId()).checkInAt(Instant.now(clock)).recordedBy(member.getId()).method(AttendanceMethod.SELF).build());
        return new SelfCheckInDtos.Result(false, gymName, branch.getName(), saved.getCheckInAt());
    }

    /**
     * Members who used to come but stopped (M7.3): active members with a current membership, a visit in
     * the last {@code days} + 60 days, and none in the last {@code days} (7-60, default 14). Quietest
     * first, at most 200. A Branch Admin gets their own branch.
     */
    @Transactional(readOnly = true)
    public List<SelfCheckInDtos.AtRiskMember> atRisk(Integer days, Long branchId) {
        Long gymId = TenantContext.getGymId();
        planFeatureGuard.require(gymId, PlanFeature.SELF_CHECK_IN);
        int quiet = days == null ? 14 : Math.max(7, Math.min(60, days));
        Long scoped = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : branchId;
        if (scoped != null) branchService.scopedBranch(scoped);
        ZoneId zone = zone(gymId);
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Instant cutoff = today.minusDays(quiet - 1L).atStartOfDay(zone).toInstant();
        Instant windowStart = today.minusDays(quiet + 60L).atStartOfDay(zone).toInstant();
        List<Object[]> rows = attendanceRepository.findAtRisk(gymId, scoped, today, cutoff, windowStart);
        Map<Long, String> branches = branchRepository.findAllById(rows.stream().map(r -> ((Number) r[4]).longValue()).distinct().toList())
                .stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
        return rows.stream().map(r -> {
            Instant last = r[5] instanceof Timestamp ts ? ts.toInstant() : (Instant) r[5];
            long since = ChronoUnit.DAYS.between(last.atZone(zone).toLocalDate(), today);
            long branch = ((Number) r[4]).longValue();
            return new SelfCheckInDtos.AtRiskMember(((Number) r[0]).longValue(), (String) r[1], (String) r[2], (String) r[3], branch,
                    branches.get(branch), last, since, ((Number) r[6]).longValue());
        }).toList();
    }

    // ---- M7.13 member punch in/out (D60) -------------------------------------------------------

    /**
     * The member's open visit, today's finished visit when nothing is open, whether they may punch in
     * now and why not (D62: one visit a day, DONE_TODAY).
     */
    @Transactional(readOnly = true)
    public PunchDtos.MemberPunchState current() {
        User member = currentMember.user();
        Attendance open = openVisit(member.getId());
        ZoneId zone = zone(member.getGymId());
        Attendance today = open == null ? todayVisit(member.getId(), LocalDate.now(clock.withZone(zone)), zone) : null;
        PunchDtos.PunchBlockReason reason = punchBlock(member);
        if (reason == null && today != null) reason = PunchDtos.PunchBlockReason.DONE_TODAY;
        boolean geofence = branchRepository.findById(member.getBranchId()).map(AttendanceService::hasGeofence).orElse(false);
        return new PunchDtos.MemberPunchState(memberDto(open, member), memberDto(today, member), reason == null && open == null,
                reason, AttendanceRules.AUTO_OUT_MINUTES, geofence);
    }

    /**
     * Punch in with the app button at the member's current branch (method APP). The M7.3 rules apply:
     * feature SELF_CHECK_IN, attendance on at the branch, a current membership, not frozen. 422 while
     * a visit is open, and once the member has visited today (D62: one visit a day, any branch). Last,
     * the branch geofence (D69).
     */
    @Transactional
    public AttendanceDto punchIn(PunchDtos.PunchInRequest location) {
        User member = currentMember.user();
        planFeatureGuard.require(member.getGymId(), PlanFeature.SELF_CHECK_IN);
        Branch branch = branchRepository.findById(member.getBranchId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Branch not found"));
        if (branch.getStatus() != BranchStatus.ACTIVE || !Boolean.TRUE.equals(branch.getAttendanceEnabled())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "This branch does not record visits right now");
        }
        ZoneId zone = zone(member.getGymId());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        if (currentMembership(member.getId(), today) == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Your membership is not active. Renew at the front desk to check in.");
        }
        refuseIfFrozen(member.getId(), today);
        if (openVisit(member.getId()) != null) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "You are already punched in");
        }
        if (todayVisit(member.getId(), today, zone) != null) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "You have already visited today");
        }
        requireInsideGeofence(branch, location);
        Attendance saved = attendanceRepository.save(Attendance.builder().gymId(branch.getGymId()).branchId(branch.getId())
                .memberId(member.getId()).checkInAt(Instant.now(clock)).recordedBy(member.getId()).method(AttendanceMethod.APP).build());
        return dto(saved, member, branch, false);
    }

    /** Punch out: closes the member's open visit now. 422 when none is open. */
    @Transactional
    public AttendanceDto punchOut() {
        User member = currentMember.user();
        Attendance open = openVisit(member.getId());
        if (open == null) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "You are not punched in");
        }
        open.setCheckOutAt(Instant.now(clock));
        attendanceRepository.save(open);
        return dto(open, member, branchRepository.findById(open.getBranchId()).orElse(null), false);
    }

    /** The branch asks for the member's location at punch-in: geofence on and coordinates set (D69). */
    private static boolean hasGeofence(Branch branch) {
        return Boolean.TRUE.equals(branch.getGeofenceEnabled()) && branch.getLatitude() != null && branch.getLongitude() != null;
    }

    /**
     * D69: within the branch radius, by a location precise enough to tell. The location is only compared
     * here: it is not stored, and no message or log line contains it.
     */
    private static void requireInsideGeofence(Branch branch, PunchDtos.PunchInRequest location) {
        if (!hasGeofence(branch)) return;
        if (location == null || location.latitude() == null || location.longitude() == null || location.accuracyM() == null) {
            throw new BusinessException(ErrorCode.LOCATION_REQUIRED,
                    "Allow location to punch in, or scan the QR code at the gym");
        }
        if (location.accuracyM() > AttendanceRules.GEOFENCE_MAX_ACCURACY_M) {
            throw new BusinessException(ErrorCode.LOCATION_REQUIRED,
                    "Your location is not precise enough. Try again in the open, or scan the QR code at the gym");
        }
        double distance = AttendanceRules.distanceMetres(location.latitude(), location.longitude(),
                branch.getLatitude().doubleValue(), branch.getLongitude().doubleValue());
        if (distance > branch.getGeofenceRadiusM()) {
            throw new BusinessException(ErrorCode.LOCATION_TOO_FAR,
                    "You need to be at " + branch.getName() + " to punch in. At the gym, you can also scan the QR code");
        }
    }

    private PunchDtos.PunchBlockReason punchBlock(User member) {
        if (!planFeatureGuard.has(member.getGymId(), PlanFeature.SELF_CHECK_IN)) return PunchDtos.PunchBlockReason.FEATURE_OFF;
        boolean recording = branchRepository.findById(member.getBranchId())
                .map(b -> b.getStatus() == BranchStatus.ACTIVE && Boolean.TRUE.equals(b.getAttendanceEnabled())).orElse(false);
        if (!recording) return PunchDtos.PunchBlockReason.ATTENDANCE_OFF;
        LocalDate today = LocalDate.now(clock.withZone(zone(member.getGymId())));
        if (currentMembership(member.getId(), today) == null) return PunchDtos.PunchBlockReason.NO_MEMBERSHIP;
        if (freezeService.frozenOn(member.getId(), today).isPresent()) return PunchDtos.PunchBlockReason.FROZEN;
        return null;
    }

    private MemberMembership currentMembership(Long memberId, LocalDate today) {
        return MemberCoverage.of(memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId), today).current();
    }

    /** The member's latest visit that started today (gym time zone) at any branch, open or closed, or null. */
    private Attendance todayVisit(Long memberId, LocalDate today, ZoneId zone) {
        return attendanceRepository.findFirstByMemberIdAndCheckInAtGreaterThanEqualOrderByCheckInAtDesc(memberId,
                today.atStartOfDay(zone).toInstant()).orElse(null);
    }

    private AttendanceDto memberDto(Attendance visit, User member) {
        return visit == null ? null : dto(visit, member, branchRepository.findById(visit.getBranchId()).orElse(null), false);
    }

    /** The member's open visit at any branch (AttendanceRules), or null. */
    private Attendance openVisit(Long memberId) {
        return attendanceRepository.findFirstByMemberIdAndCheckOutAtIsNullAndCheckInAtAfterOrderByCheckInAtDesc(memberId,
                AttendanceRules.openSince(Instant.now(clock))).orElse(null);
    }

    // ---- M7.13 staff KPIs (not feature-gated: basic attendance predates Phase 7) -----------------

    /** Today's attendance figures for one branch or, for the Gym Owner without branchId, the whole gym. */
    @Transactional(readOnly = true)
    public PunchDtos.AttendanceSummary summary(Long branchId) {
        Long gymId = TenantContext.getGymId();
        Long scope = staffScope(branchId);
        ZoneId zone = zone(gymId);
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant sevenDays = today.minusDays(NOT_COMING_DEFAULT_DAYS - 1L).atStartOfDay(zone).toInstant();
        return new PunchDtos.AttendanceSummary(today,
                attendanceRepository.countCovered(gymId, scope, today),
                attendanceRepository.countMembersCheckedIn(gymId, scope, dayStart, today.plusDays(1).atStartOfDay(zone).toInstant()),
                attendanceRepository.countOpen(gymId, scope, AttendanceRules.openSince(Instant.now(clock))),
                attendanceRepository.countCoveredWithoutVisitSince(gymId, scope, today, dayStart),
                attendanceRepository.countCoveredWithoutVisitSince(gymId, scope, today, sevenDays));
    }

    /** Visits open now (no check-out, within 180 minutes), newest first, with the member's phone. */
    @Transactional(readOnly = true)
    public List<AttendanceDto> inside(Long branchId) {
        Long scope = staffScope(branchId);
        Instant since = AttendanceRules.openSince(Instant.now(clock));
        List<Attendance> rows = scope == null
                ? attendanceRepository.findByCheckOutAtIsNullAndCheckInAtAfterOrderByCheckInAtDescIdDesc(since)
                : attendanceRepository.findByBranchIdAndCheckOutAtIsNullAndCheckInAtAfterOrderByCheckInAtDescIdDesc(scope, since);
        return toPage(new PageImpl<>(rows), true).getItems();
    }

    /**
     * Covered members (active, current unfrozen membership) with no visit in the last {@code days}
     * (1-90, default 7) including today, or never: never first, then the longest ago. At most 200.
     */
    @Transactional(readOnly = true)
    public List<PunchDtos.NotComingMember> notComing(Integer days, Long branchId) {
        int window = days == null ? NOT_COMING_DEFAULT_DAYS : days;
        if (window < 1 || window > 90) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "days must be between 1 and 90",
                    List.of(new ApiResponse.FieldErrorItem("days", "days must be between 1 and 90")));
        }
        Long gymId = TenantContext.getGymId();
        Long scope = staffScope(branchId);
        ZoneId zone = zone(gymId);
        LocalDate today = LocalDate.now(clock.withZone(zone));
        List<Object[]> rows = attendanceRepository.findCoveredWithoutVisitSince(gymId, scope, today,
                today.minusDays(window - 1L).atStartOfDay(zone).toInstant(), NOT_COMING_LIMIT);
        Map<Long, String> branches = branchRepository.findAllById(rows.stream().map(r -> ((Number) r[4]).longValue()).distinct().toList())
                .stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
        Map<Long, String> languages = userRepository.findAllById(rows.stream().map(r -> ((Number) r[0]).longValue()).toList()).stream()
                .collect(Collectors.toMap(User::getId, u -> u.getUiLanguage() == null ? "en" : u.getUiLanguage()));
        return rows.stream().map(r -> {
            Instant last = r[5] == null ? null : r[5] instanceof Timestamp ts ? ts.toInstant() : (Instant) r[5];
            LocalDate lastDay = last == null ? null : last.atZone(zone).toLocalDate();
            long branch = ((Number) r[4]).longValue();
            return new PunchDtos.NotComingMember(((Number) r[0]).longValue(), (String) r[1], (String) r[2], (String) r[3], branch,
                    branches.get(branch), lastDay, lastDay == null ? null : ChronoUnit.DAYS.between(lastDay, today),
                    languages.get(((Number) r[0]).longValue()));
        }).toList();
    }

    /**
     * Branch scope of the KPI endpoints: a Branch Admin always gets their own branch (another
     * branchId is 404); the Gym Owner one branch of the gym, or all of them when branchId is null.
     */
    private Long staffScope(Long branchId) {
        if (TenantContext.getRole() == Role.BRANCH_ADMIN) {
            Long own = TenantContext.getBranchId();
            if (branchId != null && !branchId.equals(own)) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "Branch not found");
            }
            return own;
        }
        if (branchId != null) branchService.scopedBranch(branchId);
        return branchId;
    }

    /** A frozen membership (M7.4) cannot be used to visit. */
    private void refuseIfFrozen(Long memberId, LocalDate today) {
        freezeService.frozenOn(memberId, today).ifPresent(f -> {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "The membership is frozen until %s".formatted(f.getEndDate()));
        });
    }

    private Branch enabledBranch(Long branchId) {
        if (branchId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "branchId is required",
                    List.of(new ApiResponse.FieldErrorItem("branchId", "Choose the branch")));
        }
        Branch branch = branchService.scopedBranch(branchId);
        if (!Boolean.TRUE.equals(branch.getAttendanceEnabled())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Attendance is not enabled for this branch");
        }
        return branch;
    }

    private ZoneId zone(Long gymId) {
        return ZoneId.of(gymRepository.findById(gymId).map(Gym::getTimezone).orElse("Asia/Kolkata"));
    }

    private static Pageable newestFirst(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "checkInAt").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    private PageResponse<AttendanceDto> toPage(Page<Attendance> page, boolean withPhone) {
        List<Attendance> rows = page.getContent();
        Set<Long> memberIds = rows.stream().map(Attendance::getMemberId).collect(Collectors.toSet());
        Set<Long> branchIds = rows.stream().map(Attendance::getBranchId).collect(Collectors.toSet());
        Map<Long, User> members = userRepository.findAllById(memberIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Branch> branches = branchRepository.findAllById(branchIds).stream()
                .collect(Collectors.toMap(Branch::getId, Function.identity()));
        return PageResponse.from(page, rows.stream()
                .map(a -> dto(a, members.get(a.getMemberId()), branches.get(a.getBranchId()), withPhone)).toList());
    }

    /** withPhone: staff responses carry the member's phone (M7.13); the member's own responses do not. */
    private static AttendanceDto dto(Attendance a, User member, Branch branch, boolean withPhone) {
        return new AttendanceDto(a.getId(), a.getMemberId(), member == null ? null : member.getUserCode(),
                member == null ? null : member.getFullName(), withPhone && member != null ? member.getPhone() : null,
                a.getBranchId(), branch == null ? null : branch.getName(), a.getCheckInAt(), a.getCheckOutAt(), a.getMethod());
    }
}
