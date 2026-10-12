package com.pulseport.member;

import com.pulseport.attendance.Attendance;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.SortGuard;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.member.dto.InactiveMemberDto;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Inactive members (spec 4.10 step 4, 9.7): ACTIVE members with no daily log and no attendance
 * check-in on any of the last {@code days} days before today (nor today), who joined before that
 * window. Last active = the latest of last log date, last check-in date and approval date, in the
 * gym's timezone. Staff scope follows the member's current branch (D5).
 */
@Service
public class InactiveMemberService {

    /** Days without activity before a member counts as inactive and gets a comeback nudge. */
    public static final int DEFAULT_DAYS = 7;

    static final Set<String> SORTABLE = Set.of("id", "fullName", "userCode", "approvedAt");

    @PersistenceContext
    private EntityManager entityManager;

    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;
    private final Clock clock;

    public InactiveMemberService(UserRepository userRepository, BranchRepository branchRepository, GymRepository gymRepository,
                                 Clock clock) {
        this.userRepository = userRepository;
        this.branchRepository = branchRepository;
        this.gymRepository = gymRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<InactiveMemberDto> list(int days, Long branchId, Pageable pageable) {
        if (days < 1 || days > 90) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "days must be between 1 and 90",
                    List.of(new ApiResponse.FieldErrorItem("days", "days must be between 1 and 90")));
        }
        ZoneId zone = gymZone();
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Page<User> page = userRepository.findAll(spec(today.minusDays(days), zone, scopedBranch(branchId)),
                SortGuard.allow(pageable, SORTABLE));
        List<User> members = page.getContent();
        Map<Long, LocalDate> lastActive = lastActive(members, zone);
        Map<Long, String> branchNames = branchRepository.findAllById(members.stream().map(User::getBranchId).distinct().toList())
                .stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
        return PageResponse.from(page, members.stream().map(u -> {
            LocalDate last = lastActive.get(u.getId());
            return new InactiveMemberDto(u.getId(), u.getUserCode(), u.getFullName(), u.getPhone(), u.getEmail(), u.getBranchId(),
                    branchNames.get(u.getBranchId()), last, ChronoUnit.DAYS.between(last, today));
        }).toList());
    }

    /** Dashboard figure: inactive members for {@link #DEFAULT_DAYS} days, for one branch or (null) the caller's scope. */
    @Transactional(readOnly = true)
    public long count(Long branchId, LocalDate today, ZoneId zone) {
        return userRepository.count(spec(today.minusDays(DEFAULT_DAYS), zone, branchId));
    }

    /** One member due a comeback nudge: id and the date they were last active. */
    public record NudgeCandidate(Long memberId, LocalDate lastActive) {}

    /**
     * For the daily job (no tenant context): ACTIVE members of ACTIVE or GRACE gyms whose last
     * activity, in each gym's own timezone, is before {@code since} but not before {@code oldest}.
     * The lower bound lets missed job days catch up while members inactive for long (already
     * nudged for that stretch) are not scanned again every day.
     */
    @Transactional(readOnly = true)
    public List<NudgeCandidate> nudgeCandidates(LocalDate since, LocalDate oldest) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT id, last_active FROM (
                  SELECT u.id, GREATEST(
                    (SELECT MAX(l.log_date) FROM daily_health_logs l WHERE l.member_id = u.id),
                    (SELECT MAX((a.check_in_at AT TIME ZONE g.timezone)::date) FROM attendance a WHERE a.member_id = u.id),
                    (COALESCE(u.approved_at, u.created_at) AT TIME ZONE g.timezone)::date) AS last_active
                  FROM users u JOIN gyms g ON g.id = u.gym_id
                  WHERE u.role = 'MEMBER' AND u.status = 'ACTIVE' AND g.status IN ('ACTIVE', 'GRACE')
                ) t WHERE last_active < :since AND last_active >= :oldest ORDER BY id""")
                .setParameter("since", since)
                .setParameter("oldest", oldest)
                .getResultList();
        return rows.stream().map(r -> new NudgeCandidate(((Number) r[0]).longValue(), toLocalDate(r[1]))).toList();
    }

    /** Members with no activity on or after sinceDate who joined before it. */
    private static Specification<User> spec(LocalDate sinceDate, ZoneId zone, Long branchId) {
        Instant since = sinceDate.atStartOfDay(zone).toInstant();
        return (root, query, cb) -> {
            Subquery<Long> logs = query.subquery(Long.class);
            Root<DailyHealthLog> l = logs.from(DailyHealthLog.class);
            logs.select(l.get("id")).where(cb.equal(l.get("memberId"), root.get("id")),
                    cb.greaterThanOrEqualTo(l.get("logDate"), sinceDate));
            Subquery<Long> visits = query.subquery(Long.class);
            Root<Attendance> a = visits.from(Attendance.class);
            visits.select(a.get("id")).where(cb.equal(a.get("memberId"), root.get("id")),
                    cb.greaterThanOrEqualTo(a.get("checkInAt"), since));
            return cb.and(
                    cb.equal(root.get("role"), Role.MEMBER),
                    cb.equal(root.get("status"), "ACTIVE"),
                    branchId == null ? cb.conjunction() : cb.equal(root.get("branchId"), branchId),
                    cb.lessThan(cb.coalesce(root.<Instant>get("approvedAt"), root.<Instant>get("createdAt")), since),
                    cb.not(cb.exists(logs)),
                    cb.not(cb.exists(visits)));
        };
    }

    private Map<Long, LocalDate> lastActive(List<User> members, ZoneId zone) {
        Map<Long, LocalDate> result = new HashMap<>();
        for (User u : members) {
            Instant joined = u.getApprovedAt() != null ? u.getApprovedAt() : u.getCreatedAt();
            result.put(u.getId(), joined.atZone(zone).toLocalDate());
        }
        if (members.isEmpty()) {
            return result;
        }
        List<Long> ids = members.stream().map(User::getId).toList();
        for (Object[] row : entityManager.createQuery("SELECT l.memberId, MAX(l.logDate) FROM DailyHealthLog l "
                + "WHERE l.memberId IN :ids GROUP BY l.memberId", Object[].class).setParameter("ids", ids).getResultList()) {
            result.merge((Long) row[0], (LocalDate) row[1], InactiveMemberService::later);
        }
        for (Object[] row : entityManager.createQuery("SELECT a.memberId, MAX(a.checkInAt) FROM Attendance a "
                + "WHERE a.memberId IN :ids GROUP BY a.memberId", Object[].class).setParameter("ids", ids).getResultList()) {
            result.merge((Long) row[0], ((Instant) row[1]).atZone(zone).toLocalDate(), InactiveMemberService::later);
        }
        return result;
    }

    private Long scopedBranch(Long branchId) {
        return TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : branchId;
    }

    private ZoneId gymZone() {
        return ZoneId.of(gymRepository.findById(TenantContext.getGymId()).map(Gym::getTimezone).orElse("Asia/Kolkata"));
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate toLocalDate(Object value) {
        return value instanceof LocalDate d ? d : ((Date) value).toLocalDate();
    }
}
