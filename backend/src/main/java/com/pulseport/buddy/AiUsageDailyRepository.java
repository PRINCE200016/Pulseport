package com.pulseport.buddy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;

/** Usage counters; the member id always comes from the JWT (D4). */
@Repository
public interface AiUsageDailyRepository extends JpaRepository<AiUsageDaily, Long> {

    @Query(value = "SELECT COALESCE(MAX(request_count), 0) FROM ai_usage_daily WHERE member_id = :memberId AND usage_date = :day",
            nativeQuery = true)
    int usedOn(@Param("memberId") Long memberId, @Param("day") LocalDate day);

    /**
     * Successful AI calls on that date across the platform (D35 cap): chat messages of all members plus
     * weekly recaps written since {@code since}.
     */
    @Query(value = "SELECT (SELECT COALESCE(SUM(request_count), 0) FROM ai_usage_daily WHERE usage_date = :day) "
            + "+ (SELECT COUNT(*) FROM ai_weekly_recaps WHERE created_at >= :since)", nativeQuery = true)
    long usedByAllOn(@Param("day") LocalDate day, @Param("since") Instant since);

    /**
     * Takes one message from the member's daily allowance in a single statement, so parallel requests
     * can never go over the limit. Returns 1 when taken, 0 when the limit is already reached.
     */
    @Modifying
    @Query(value = "INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count, tokens_used) "
            + "VALUES (:gymId, :memberId, :day, 1, 0) ON CONFLICT (member_id, usage_date) DO UPDATE "
            + "SET request_count = ai_usage_daily.request_count + 1 WHERE ai_usage_daily.request_count < :limit",
            nativeQuery = true)
    int reserve(@Param("gymId") Long gymId, @Param("memberId") Long memberId, @Param("day") LocalDate day,
                @Param("limit") int limit);

    /** Gives a reserved message back when the provider did not answer. */
    @Modifying
    @Query(value = "UPDATE ai_usage_daily SET request_count = request_count - 1 "
            + "WHERE member_id = :memberId AND usage_date = :day AND request_count > 0", nativeQuery = true)
    int release(@Param("memberId") Long memberId, @Param("day") LocalDate day);

    @Modifying
    @Query(value = "UPDATE ai_usage_daily SET tokens_used = tokens_used + :tokens WHERE member_id = :memberId AND usage_date = :day",
            nativeQuery = true)
    int addTokens(@Param("memberId") Long memberId, @Param("day") LocalDate day, @Param("tokens") int tokens);
}
