package com.pulseport.health;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Always queried by member id (D4, D5). */
@Repository
public interface WorkoutLogRepository extends JpaRepository<WorkoutLog, Long> {

    long countByMemberId(Long memberId);
    /** [memberId, workouts, total minutes] in [from, to] for the activity report (M6.1); members already in scope. */
    @Query("SELECT w.memberId, COUNT(w), SUM(w.durationMinutes) FROM WorkoutLog w WHERE w.memberId IN :memberIds "
            + "AND w.logDate BETWEEN :from AND :to GROUP BY w.memberId")
    List<Object[]> summarizeByMember(@Param("memberIds") Collection<Long> memberIds, @Param("from") LocalDate from,
                                     @Param("to") LocalDate to);

    List<WorkoutLog> findByMemberIdAndLogDateOrderByIdAsc(Long memberId, LocalDate logDate);

    boolean existsByMemberIdAndExternalId(Long memberId, String externalId);

    List<WorkoutLog> findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(Long memberId, LocalDate from, LocalDate to);

    List<WorkoutLog> findByMemberIdAndLogDateBetweenOrderByLogDateDescIdDesc(Long memberId, LocalDate from, LocalDate to,
                                                                            Pageable pageable);

    /** Days up to {@code to} with a workout the member logged (not synced from the phone): XP (D87, D91). */
    @Query("SELECT DISTINCT w.logDate FROM WorkoutLog w WHERE w.memberId = :memberId "
            + "AND w.source <> com.pulseport.health.LogSource.MOBILE_APP AND w.logDate <= :to")
    List<LocalDate> findLoggedDates(@Param("memberId") Long memberId, @Param("to") LocalDate to);

    /** The member's latest logged (not synced) workout day up to {@code to}, or null (D92). */
    @Query("SELECT MAX(w.logDate) FROM WorkoutLog w WHERE w.memberId = :memberId "
            + "AND w.source <> com.pulseport.health.LogSource.MOBILE_APP AND w.logDate <= :to")
    LocalDate findLastLoggedDate(@Param("memberId") Long memberId, @Param("to") LocalDate to);

    /** [body part, last day] over the member's whole logged history up to {@code to} (D92). */
    @Query("SELECT p, MAX(w.logDate) FROM WorkoutLog w JOIN w.bodyParts p WHERE w.memberId = :memberId "
            + "AND w.source <> com.pulseport.health.LogSource.MOBILE_APP AND w.logDate <= :to GROUP BY p")
    List<Object[]> findLastDateByBodyPart(@Param("memberId") Long memberId, @Param("to") LocalDate to);

    /**
     * [exerciseId, sets, reps, weightKg, logDate] of the member's logged exercises among {@code ids} from
     * {@code from} to {@code to}, newest first (the "same as last time" suggestion, D91).
     */
    @Query("SELECT e.exerciseId, e.sets, e.reps, e.weightKg, w.logDate FROM WorkoutLog w JOIN w.exercises e "
            + "WHERE w.memberId = :memberId AND e.exerciseId IN :ids AND w.logDate BETWEEN :from AND :to "
            + "ORDER BY w.logDate DESC, w.id DESC")
    List<Object[]> findExerciseHistory(@Param("memberId") Long memberId, @Param("ids") Collection<Long> ids,
                                       @Param("from") LocalDate from, @Param("to") LocalDate to);
}
