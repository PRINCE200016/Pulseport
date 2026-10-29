package com.pulseport.health;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Always queried by member id: members see only their own rows (D4), staff after a scope check (D5). */
@Repository
public interface DailyHealthLogRepository extends JpaRepository<DailyHealthLog, Long> {

    Optional<DailyHealthLog> findByMemberIdAndLogDate(Long memberId, LocalDate logDate);

    List<DailyHealthLog> findByMemberIdAndLogDateBetweenOrderByLogDateAsc(Long memberId, LocalDate from, LocalDate to);

    /** Every logged day of the member, oldest first (streaks and badges). */
    @Query("SELECT new com.pulseport.health.LoggedDay(l.logDate, l.steps, l.sleepMinutes) FROM DailyHealthLog l "
            + "WHERE l.memberId = :memberId ORDER BY l.logDate")
    List<LoggedDay> findLoggedDays(@Param("memberId") Long memberId);

    /** Every logged day of the member up to {@code to}, with what XP and the game stats need (D87). */
    @Query("SELECT new com.pulseport.health.GameDay(l.logDate, l.steps, l.sleepMinutes, l.waterGlasses, l.mood) "
            + "FROM DailyHealthLog l WHERE l.memberId = :memberId AND l.logDate <= :to")
    List<GameDay> findGameDays(@Param("memberId") Long memberId, @Param("to") LocalDate to);

    /** The member's latest logged day, or null. */
    @Query("SELECT MAX(l.logDate) FROM DailyHealthLog l WHERE l.memberId = :memberId")
    LocalDate findLastLogDate(@Param("memberId") Long memberId);

    /**
     * [log_date, members who logged] per day for the dashboard trend. Scope follows the member's
     * current branch (D5): the users join carries the Branch Admin filter; branchId narrows on it.
     */
    @Query("SELECT l.logDate, COUNT(DISTINCT l.memberId) FROM DailyHealthLog l, User u WHERE u.id = l.memberId "
            + "AND l.logDate BETWEEN :from AND :to AND (:branchId IS NULL OR u.branchId = :branchId) GROUP BY l.logDate")
    List<Object[]> countLoggedMembersPerDay(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("branchId") Long branchId);

    /**
     * [memberId, days logged, avg steps, avg sleep minutes, avg water glasses, calories] in [from, to]
     * for the activity report (M6.1). Averages count logged values only (D32); sleep only as an
     * average (D14). Callers pass only members already in scope and with health-data consent.
     */
    @Query("SELECT l.memberId, COUNT(l), AVG(l.steps), AVG(l.sleepMinutes), AVG(l.waterGlasses), SUM(l.totalCaloriesBurned) "
            + "FROM DailyHealthLog l WHERE l.memberId IN :memberIds AND l.logDate BETWEEN :from AND :to GROUP BY l.memberId")
    List<Object[]> summarizeByMember(@Param("memberIds") Collection<Long> memberIds, @Param("from") LocalDate from,
                                     @Param("to") LocalDate to);

    /**
     * Members with health-data consent who logged at least once in [from, to] (branch summary,
     * M6.1). Scope follows the member's current branch (D5).
     */
    @Query("SELECT COUNT(DISTINCT l.memberId) FROM DailyHealthLog l, User u, MemberProfile p WHERE u.id = l.memberId "
            + "AND p.userId = l.memberId AND p.healthDataConsent = true AND l.logDate BETWEEN :from AND :to "
            + "AND (:branchId IS NULL OR u.branchId = :branchId)")
    long countConsentingMembersWhoLogged(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("branchId") Long branchId);
}
