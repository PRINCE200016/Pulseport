package com.pulseport.attendance;

import com.pulseport.attendance.dto.AttendanceDto;
import com.pulseport.attendance.dto.CheckInRequest;
import com.pulseport.attendance.dto.MyAttendanceDto;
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
        if (attendanceRepository.existsByMemberIdAndCheckOutAtIsNullAndCheckInAtGreaterThanEqual(member.getId(),
                LocalDate.now(clock.withZone(zone)).atStartOfDay(zone).toInstant())) {
            throw new BusinessException(ErrorCode.DUPLICATE, "This member is already checked in");
        }
        Attendance saved = attendanceRepository.save(Attendance.builder().gymId(branch.getGymId()).branchId(branch.getId())
                .memberId(member.getId()).checkInAt(Instant.now(clock)).recordedBy(TenantContext.getUserId()).build());
        return new Recorded(saved.getId(), saved.getGymId(), dto(saved, member, branch));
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
        return new Recorded(attendance.getId(), attendance.getGymId(), dto(attendance, member, branch));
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
        return toPage(page);
    }

    /** The member's own visits, newest first, and whether their branch records attendance now. */
    @Transactional(readOnly = true)
    public MyAttendanceDto mine(Pageable pageable) {
        User member = currentMember.user();
        boolean enabled = branchRepository.findById(member.getBranchId()).map(b -> Boolean.TRUE.equals(b.getAttendanceEnabled()))
                .orElse(false);
        return new MyAttendanceDto(enabled, toPage(attendanceRepository.findByMemberId(member.getId(), newestFirst(pageable))));
    }

    /**
     * A member checks in by scanning their branch's check-in QR (M7.3, feature SELF_CHECK_IN). The
     * branch must be of the member's gym, record attendance, and be covered by the member's current
     * membership (their own branch, or any branch with an all-branches plan). Once a day per branch:
     * a second scan returns the first visit.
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
        Attendance earlier = attendanceRepository.findFirstByMemberIdAndBranchIdAndCheckInAtGreaterThanEqualOrderByCheckInAtDesc(
                member.getId(), branch.getId(), today.atStartOfDay(zone).toInstant()).orElse(null);
        if (earlier != null) {
            return new SelfCheckInDtos.Result(true, gymName, branch.getName(), earlier.getCheckInAt());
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

    private PageResponse<AttendanceDto> toPage(Page<Attendance> page) {
        List<Attendance> rows = page.getContent();
        Set<Long> memberIds = rows.stream().map(Attendance::getMemberId).collect(Collectors.toSet());
        Set<Long> branchIds = rows.stream().map(Attendance::getBranchId).collect(Collectors.toSet());
        Map<Long, User> members = userRepository.findAllById(memberIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Branch> branches = branchRepository.findAllById(branchIds).stream()
                .collect(Collectors.toMap(Branch::getId, Function.identity()));
        return PageResponse.from(page, rows.stream()
                .map(a -> dto(a, members.get(a.getMemberId()), branches.get(a.getBranchId()))).toList());
    }

    private static AttendanceDto dto(Attendance a, User member, Branch branch) {
        return new AttendanceDto(a.getId(), a.getMemberId(), member == null ? null : member.getUserCode(),
                member == null ? null : member.getFullName(), a.getBranchId(), branch == null ? null : branch.getName(),
                a.getCheckInAt(), a.getCheckOutAt(), a.getMethod());
    }
}
