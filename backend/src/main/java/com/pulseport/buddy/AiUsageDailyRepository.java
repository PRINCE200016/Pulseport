package com.pulseport.buddy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Usage counters; the member id always comes from the JWT (D4). */
@Repository
public interface AiUsageDailyRepository extends JpaRepository<AiUsageDaily, Long> {

    @Query(value = "SELECT COALESCE(MAX(request_count), 0) FROM ai_usage_daily WHERE member_id = :memberId AND usage_date = :day",
            nativeQuery = true)
    int usedOn(@Param("memberId") Long memberId, @Param("day") LocalDate day);

    /**
     * Successful AI calls on that date across the platform (D35 cap): chat messages of all members, Staff
     * Pulsy replies (D38), weekly recaps and AI-written member reports (D97) since {@code since}.
     */
    @Query(value = "SELECT (SELECT COALESCE(SUM(request_count), 0) FROM ai_usage_daily WHERE usage_date = :day) "
            + "+ (SELECT COALESCE(SUM(request_count), 0) FROM staff_ai_usage_daily WHERE usage_date = :day) "
            + "+ (SELECT COUNT(*) FROM ai_weekly_recaps WHERE created_at >= :since) "
            + "+ (SELECT COUNT(*) FROM member_reports WHERE source = 'AI' AND created_at >= :since)", nativeQuery = true)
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

    // Platform AI usage (M6.1). Platform-wide by design: only the Platform Admin endpoint calls these,
    // and a null gymId means every gym.

    /** [requests, tokens, distinct members, distinct gyms] in [from, to]. */
    @Query(value = "SELECT COALESCE(SUM(request_count), 0), COALESCE(SUM(tokens_used), 0), COUNT(DISTINCT member_id), "
            + "COUNT(DISTINCT gym_id) FROM ai_usage_daily WHERE usage_date BETWEEN :from AND :to "
            + "AND (CAST(:gymId AS BIGINT) IS NULL OR gym_id = :gymId) AND request_count > 0", nativeQuery = true)
    List<Object[]> totals(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("gymId") Long gymId);

    /** [usage_date, requests, tokens] per date with usage in [from, to]. */
    @Query(value = "SELECT usage_date, SUM(request_count), SUM(tokens_used) FROM ai_usage_daily "
            + "WHERE usage_date BETWEEN :from AND :to AND (CAST(:gymId AS BIGINT) IS NULL OR gym_id = :gymId) "
            + "GROUP BY usage_date", nativeQuery = true)
    List<Object[]> byDay(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("gymId") Long gymId);

    /** [gym id, gym code, name, status, requests, tokens, members, last date used] per gym, most requests first. */
    @Query(value = "SELECT g.id, g.gym_code, g.name, g.status, SUM(a.request_count) AS requests, SUM(a.tokens_used), "
            + "COUNT(DISTINCT a.member_id), MAX(a.usage_date) FROM ai_usage_daily a JOIN gyms g ON g.id = a.gym_id "
            + "WHERE a.usage_date BETWEEN :from AND :to AND (CAST(:gymId AS BIGINT) IS NULL OR a.gym_id = :gymId) "
            + "AND a.request_count > 0 GROUP BY g.id, g.gym_code, g.name, g.status ORDER BY requests DESC, g.name, g.id",
            nativeQuery = true)
    List<Object[]> byGym(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("gymId") Long gymId);
}
