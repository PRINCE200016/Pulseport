package com.pulseport.health;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Always queried by member id (D4, D5). */
@Repository
public interface WeightLogRepository extends JpaRepository<WeightLog, Long> {

    Optional<WeightLog> findByMemberIdAndLogDate(Long memberId, LocalDate logDate);

    /** The latest weight on or before a day: the weight used for that day (spec 8.4). */
    Optional<WeightLog> findFirstByMemberIdAndLogDateLessThanEqualOrderByLogDateDesc(Long memberId, LocalDate logDate);

    List<WeightLog> findByMemberIdAndLogDateBetweenOrderByLogDateAsc(Long memberId, LocalDate from, LocalDate to);

    /** Every day the member logged a weight, up to {@code to} (XP, D87). One row per day. */
    @Query("SELECT w.logDate FROM WeightLog w WHERE w.memberId = :memberId AND w.logDate <= :to")
    List<LocalDate> findLogDates(@Param("memberId") Long memberId, @Param("to") LocalDate to);
}
