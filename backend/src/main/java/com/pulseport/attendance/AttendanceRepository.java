package com.pulseport.attendance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    Page<Attendance> findByCheckInAtGreaterThanEqualAndCheckInAtLessThan(Instant from, Instant to, Pageable pageable);

    Page<Attendance> findByBranchIdAndCheckInAtGreaterThanEqualAndCheckInAtLessThan(Long branchId, Instant from, Instant to,
                                                                                   Pageable pageable);

    Page<Attendance> findByMemberId(Long memberId, Pageable pageable);

    boolean existsByMemberIdAndCheckOutAtIsNullAndCheckInAtGreaterThanEqual(Long memberId, Instant from);

    /** The member's visit at the branch since the start of today, if any (self check-in is once a day per branch). */
    Optional<Attendance> findFirstByMemberIdAndBranchIdAndCheckInAtGreaterThanEqualOrderByCheckInAtDesc(Long memberId, Long branchId,
                                                                                                       Instant from);

    /**
     * At-risk members (M7.3): active members with a current membership whose last visit is before
     * {@code cutoff} but within the window since {@code windowStart}, quietest first. Native, so the gym
     * is passed explicitly (outside the Hibernate filters).
     */
    @Query(value = "SELECT u.id, u.user_code, u.full_name, u.phone, u.branch_id, MAX(a.check_in_at) AS last_visit, COUNT(a.id) AS visits "
            + "FROM users u JOIN attendance a ON a.member_id = u.id AND a.check_in_at >= :windowStart "
            + "WHERE u.gym_id = :gymId AND u.role = 'MEMBER' AND u.status = 'ACTIVE' "
            + "AND (CAST(:branchId AS BIGINT) IS NULL OR u.branch_id = CAST(:branchId AS BIGINT)) "
            + "AND EXISTS (SELECT 1 FROM member_memberships m WHERE m.member_id = u.id AND m.status = 'ACTIVE' "
            + "AND m.start_date <= :today AND m.end_date >= :today) "
            + "GROUP BY u.id, u.user_code, u.full_name, u.phone, u.branch_id HAVING MAX(a.check_in_at) < :cutoff "
            + "ORDER BY MAX(a.check_in_at) ASC LIMIT 200", nativeQuery = true)
    List<Object[]> findAtRisk(@Param("gymId") Long gymId, @Param("branchId") Long branchId, @Param("today") LocalDate today,
                              @Param("cutoff") Instant cutoff, @Param("windowStart") Instant windowStart);
}
