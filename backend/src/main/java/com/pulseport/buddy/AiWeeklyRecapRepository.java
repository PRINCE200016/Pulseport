package com.pulseport.buddy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/** Always queried by member id (D4). */
@Repository
public interface AiWeeklyRecapRepository extends JpaRepository<AiWeeklyRecap, Long> {

    Optional<AiWeeklyRecap> findByMemberIdAndWeekStart(Long memberId, LocalDate weekStart);

    /** Race-safe: when two first requests arrive together, the first stored recap wins. */
    @Modifying
    @Query(value = "INSERT INTO ai_weekly_recaps (gym_id, member_id, week_start, content, created_at) "
            + "VALUES (:gymId, :memberId, :weekStart, :content, :createdAt) ON CONFLICT (member_id, week_start) DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("gymId") Long gymId, @Param("memberId") Long memberId, @Param("weekStart") LocalDate weekStart,
                       @Param("content") String content, @Param("createdAt") Instant createdAt);
}
