package com.pulseport.fitplan;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkoutCompletionRepository extends JpaRepository<WorkoutCompletion, Long> {

    Optional<WorkoutCompletion> findByMemberIdAndDoneDate(Long memberId, LocalDate doneDate);

    List<WorkoutCompletion> findByMemberIdAndDoneDateBetweenOrderByDoneDateDesc(Long memberId, LocalDate from, LocalDate to);

    /** Every day the member ticked a workout as done, up to {@code to} (XP, D87). One row per day. */
    @Query("SELECT c.doneDate FROM WorkoutCompletion c WHERE c.memberId = :memberId AND c.doneDate <= :to")
    List<LocalDate> findDoneDates(@Param("memberId") Long memberId, @Param("to") LocalDate to);
}
