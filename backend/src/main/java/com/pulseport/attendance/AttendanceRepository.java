package com.pulseport.attendance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /** The member's visits that began in [from, to), earliest first (the workout suggestion, D91). */
    List<Attendance> findByMemberIdAndCheckInAtGreaterThanEqualAndCheckInAtLessThanOrderByCheckInAtAsc(Long memberId, Instant from,
                                                                                                         Instant to);

    /** Check-in times of all the member's visits before {@code before} (XP and consistency, D87); at most one a day (D62). */
    @Query("SELECT a.checkInAt FROM Attendance a WHERE a.memberId = :memberId AND a.checkInAt < :before")
    List<Instant> findCheckInTimes(@Param("memberId") Long memberId, @Param("before") Instant before);

    // ---- M7.13 open visits (AttendanceRules: no check-out, checked in after `since`) ----

    /** The member's open visit at any branch of the gym, newest first. */
    Optional<Attendance> findFirstByMemberIdAndCheckOutAtIsNullAndCheckInAtAfterOrderByCheckInAtDesc(Long memberId, Instant since);

    /** The member's latest visit since {@code from} (start of today), open or closed: one visit a day (D62). */
    Optional<Attendance> findFirstByMemberIdAndCheckInAtGreaterThanEqualOrderByCheckInAtDesc(Long memberId, Instant from);

    /** Inside now, across the caller's scope (tenant filters), newest first. */
    List<Attendance> findByCheckOutAtIsNullAndCheckInAtAfterOrderByCheckInAtDescIdDesc(Instant since);

    List<Attendance> findByBranchIdAndCheckOutAtIsNullAndCheckInAtAfterOrderByCheckInAtDescIdDesc(Long branchId, Instant since);

    /** Daily job (no tenant context): closes visits left open past the auto check-out time at check-in + 180 minutes. */
    @Modifying
    // Standard SQL interval literal: PostgreSQL in production, H2 in some tests
    @Query(value = "UPDATE attendance SET check_out_at = check_in_at + INTERVAL '" + AttendanceRules.AUTO_OUT_MINUTES + "' MINUTE "
            + "WHERE check_out_at IS NULL AND check_in_at <= :cutoff", nativeQuery = true)
    int autoCheckOut(@Param("cutoff") Instant cutoff);

    // ---- M7.13 KPIs. Native, so the gym is passed explicitly (outside the Hibernate filters). "Covered"
    // members: ACTIVE members with an ACTIVE membership covering today and no freeze covering today. ----

    String COVERED = "FROM users u WHERE u.gym_id = :gymId AND u.role = 'MEMBER' AND u.status = 'ACTIVE' "
            + "AND (CAST(:branchId AS BIGINT) IS NULL OR u.branch_id = CAST(:branchId AS BIGINT)) "
            + "AND EXISTS (SELECT 1 FROM member_memberships m WHERE m.member_id = u.id AND m.status = 'ACTIVE' "
            + "AND m.start_date <= :today AND m.end_date >= :today) "
            + "AND NOT EXISTS (SELECT 1 FROM membership_freezes f WHERE f.member_id = u.id AND f.start_date <= :today "
            + "AND :today <= COALESCE(f.ended_early_on - 1, f.end_date)) ";

    @Query(value = "SELECT COUNT(*) " + COVERED, nativeQuery = true)
    long countCovered(@Param("gymId") Long gymId, @Param("branchId") Long branchId, @Param("today") LocalDate today);

    /** Covered members with no visit since {@code since} (at any branch). */
    @Query(value = "SELECT COUNT(*) " + COVERED
            + "AND NOT EXISTS (SELECT 1 FROM attendance a WHERE a.member_id = u.id AND a.check_in_at >= :since)", nativeQuery = true)
    long countCoveredWithoutVisitSince(@Param("gymId") Long gymId, @Param("branchId") Long branchId, @Param("today") LocalDate today,
                                       @Param("since") Instant since);

    /** Covered members with no visit since {@code since}, with their last visit ever (null if never): never first, then longest ago. */
    @Query(value = "SELECT u.id, u.user_code, u.full_name, u.phone, u.branch_id, "
            + "(SELECT MAX(a.check_in_at) FROM attendance a WHERE a.member_id = u.id) AS last_visit " + COVERED
            + "AND NOT EXISTS (SELECT 1 FROM attendance a WHERE a.member_id = u.id AND a.check_in_at >= :since) "
            + "ORDER BY last_visit ASC NULLS FIRST, u.full_name ASC, u.id ASC LIMIT :limit", nativeQuery = true)
    List<Object[]> findCoveredWithoutVisitSince(@Param("gymId") Long gymId, @Param("branchId") Long branchId,
                                                @Param("today") LocalDate today, @Param("since") Instant since, @Param("limit") int limit);

    /** Distinct members who checked in at the scope's branches in [from, to). */
    @Query(value = "SELECT COUNT(DISTINCT a.member_id) FROM attendance a WHERE a.gym_id = :gymId "
            + "AND (CAST(:branchId AS BIGINT) IS NULL OR a.branch_id = CAST(:branchId AS BIGINT)) "
            + "AND a.check_in_at >= :from AND a.check_in_at < :to", nativeQuery = true)
    long countMembersCheckedIn(@Param("gymId") Long gymId, @Param("branchId") Long branchId, @Param("from") Instant from,
                               @Param("to") Instant to);

    /** [branch_id, visits, distinct members] per branch for check-ins in [from, to) (the monthly report, D84). */
    @Query(value = "SELECT a.branch_id, COUNT(*), COUNT(DISTINCT a.member_id) FROM attendance a WHERE a.gym_id = :gymId "
            + "AND a.check_in_at >= :from AND a.check_in_at < :to GROUP BY a.branch_id", nativeQuery = true)
    List<Object[]> countVisitsByBranch(@Param("gymId") Long gymId, @Param("from") Instant from, @Param("to") Instant to);

    @Query(value = "SELECT COUNT(*) FROM attendance a WHERE a.gym_id = :gymId "
            + "AND (CAST(:branchId AS BIGINT) IS NULL OR a.branch_id = CAST(:branchId AS BIGINT)) "
            + "AND a.check_out_at IS NULL AND a.check_in_at > :since", nativeQuery = true)
    long countOpen(@Param("gymId") Long gymId, @Param("branchId") Long branchId, @Param("since") Instant since);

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
