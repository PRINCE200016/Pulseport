package com.pulseport.attendance;

import com.pulseport.attendance.dto.AttendanceDto;
import com.pulseport.attendance.dto.CheckInRequest;
import com.pulseport.attendance.dto.MyAttendanceDto;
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
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.CurrentMember;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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
                a.getCheckInAt(), a.getCheckOutAt());
    }
}
