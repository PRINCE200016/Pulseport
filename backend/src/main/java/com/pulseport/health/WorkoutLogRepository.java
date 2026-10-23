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
}
