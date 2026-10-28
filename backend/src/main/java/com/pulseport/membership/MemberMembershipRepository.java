package com.pulseport.membership;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Queries are tenant-filtered by Hibernate; never add a gym or branch condition by hand. */
@Repository
public interface MemberMembershipRepository extends JpaRepository<MemberMembership, Long> {

    List<MemberMembership> findByMemberIdOrderByStartDateDescIdDesc(Long memberId);

    List<MemberMembership> findByMemberIdInAndStatus(Collection<Long> memberIds, MembershipStatus status);

    /** Last day of paid-up coverage across the member's ACTIVE memberships. */
    @Query("SELECT MAX(m.endDate) FROM MemberMembership m WHERE m.memberId = :memberId AND m.status = :status")
    Optional<LocalDate> findLastEndDate(@Param("memberId") Long memberId, @Param("status") MembershipStatus status);

    /** Members of the renewals-due list for [from, to] (same rules as findRenewalsDue), for the dashboard. */
    @Query("SELECT COUNT(DISTINCT m.memberId) FROM MemberMembership m, User u WHERE u.id = m.memberId AND u.status = 'ACTIVE' "
            + "AND m.status = com.pulseport.membership.MembershipStatus.ACTIVE AND m.endDate BETWEEN :from AND :to "
            + "AND (:branchId IS NULL OR u.branchId = :branchId) "
            + "AND NOT EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
            + "AND n.status = com.pulseport.membership.MembershipStatus.ACTIVE AND n.startDate > m.endDate)")
    long countRenewalsDue(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("branchId") Long branchId);

    /**
     * ACTIVE members whose membership ended in [from, to] and who are not covered from today on
     * (no ACTIVE membership ending today or later): lapsed this month, for the dashboard.
     */
    @Query("SELECT COUNT(DISTINCT m.memberId) FROM MemberMembership m, User u WHERE u.id = m.memberId AND u.status = 'ACTIVE' "
            + "AND m.status <> com.pulseport.membership.MembershipStatus.CANCELLED AND m.endDate BETWEEN :from AND :to "
            + "AND (:branchId IS NULL OR u.branchId = :branchId) "
            + "AND NOT EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
            + "AND n.status = com.pulseport.membership.MembershipStatus.ACTIVE AND n.endDate >= :today)")
    long countLapsed(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("today") LocalDate today,
                     @Param("branchId") Long branchId);

    /** Members whose non-cancelled membership ended in [from, to]: renewals due (the monthly report, D84). */
    @Query("SELECT COUNT(DISTINCT m.memberId) FROM MemberMembership m "
            + "WHERE m.status <> com.pulseport.membership.MembershipStatus.CANCELLED AND m.endDate BETWEEN :from AND :to")
    long countMembersEndedBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Of those, members with a later non-cancelled membership: renewals done (D84). */
    @Query("SELECT COUNT(DISTINCT m.memberId) FROM MemberMembership m "
            + "WHERE m.status <> com.pulseport.membership.MembershipStatus.CANCELLED AND m.endDate BETWEEN :from AND :to "
            + "AND EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
            + "AND n.status <> com.pulseport.membership.MembershipStatus.CANCELLED AND n.startDate > m.endDate)")
    long countMembersRenewedBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /**
     * [count, sum of recorded amounts] of non-cancelled memberships starting in [from, to], by the
     * branch that sold them (branch summary, M6.1). Amounts are what staff recorded; null if none.
     */
    @Query("SELECT COUNT(m), SUM(m.amount) FROM MemberMembership m "
            + "WHERE m.status <> com.pulseport.membership.MembershipStatus.CANCELLED AND m.startDate BETWEEN :from AND :to "
            + "AND (:branchId IS NULL OR m.branchId = :branchId)")
    List<Object[]> sumStarted(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("branchId") Long branchId);

    /** ACTIVE memberships whose last day is before today (to be marked EXPIRED). */
    @Query("SELECT m FROM MemberMembership m WHERE m.status = com.pulseport.membership.MembershipStatus.ACTIVE "
            + "AND m.endDate < :today ORDER BY m.id")
    List<MemberMembership> findActiveEndedBefore(@Param("today") LocalDate today);

    /**
     * ACTIVE memberships of ACTIVE members ending in [from, to] that were not renewed (no later
     * ACTIVE membership); for membership expiry reminders (M4.2).
     */
    @Query("SELECT m FROM MemberMembership m, User u WHERE u.id = m.memberId AND u.status = 'ACTIVE' "
            + "AND m.status = com.pulseport.membership.MembershipStatus.ACTIVE AND m.endDate BETWEEN :from AND :to "
            + "AND NOT EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
            + "AND n.status = com.pulseport.membership.MembershipStatus.ACTIVE AND n.startDate > m.endDate) ORDER BY m.id")
    List<MemberMembership> findDueForReminder(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** ACTIVE memberships of the member that overlap [start, end]. */
    @Query("SELECT m FROM MemberMembership m WHERE m.memberId = :memberId AND m.status = :status "
            + "AND m.startDate <= :end AND m.endDate >= :start")
    List<MemberMembership> findOverlapping(@Param("memberId") Long memberId, @Param("status") MembershipStatus status,
                                           @Param("start") LocalDate start, @Param("end") LocalDate end);

    /**
     * ACTIVE memberships ending in [from, to] with no later ACTIVE membership of the same member (not
     * renewed), of ACTIVE members. Branch scope is the member's CURRENT branch (D5): the users join
     * carries the Branch Admin's filter, and branchId narrows on u.branchId.
     */
    @Query(value = "SELECT m FROM MemberMembership m, User u WHERE u.id = m.memberId AND u.status = 'ACTIVE' "
            + "AND m.status = com.pulseport.membership.MembershipStatus.ACTIVE AND m.endDate BETWEEN :from AND :to "
            + "AND (:branchId IS NULL OR u.branchId = :branchId) "
            + "AND NOT EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
            + "AND n.status = com.pulseport.membership.MembershipStatus.ACTIVE AND n.startDate > m.endDate)",
            countQuery = "SELECT COUNT(m) FROM MemberMembership m, User u WHERE u.id = m.memberId AND u.status = 'ACTIVE' "
                    + "AND m.status = com.pulseport.membership.MembershipStatus.ACTIVE AND m.endDate BETWEEN :from AND :to "
                    + "AND (:branchId IS NULL OR u.branchId = :branchId) "
                    + "AND NOT EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
                    + "AND n.status = com.pulseport.membership.MembershipStatus.ACTIVE AND n.startDate > m.endDate)")
    Page<MemberMembership> findRenewalsDue(@Param("from") LocalDate from, @Param("to") LocalDate to,
                                           @Param("branchId") Long branchId, Pageable pageable);
}
