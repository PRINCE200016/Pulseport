package com.pulseport.buddy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/**
 * ai_usage_daily through native queries: counts are by member id from the token (D4) or, for the
 * global cap and the platform report, deliberately across all gyms (a tenant filter must never
 * shrink a limit count, as in D29).
 */
@Repository
public interface AiUsageRepository extends JpaRepository<AiMessage, Long> {

    @Query(value = "SELECT COALESCE(MAX(request_count), 0) FROM ai_usage_daily WHERE member_id = :memberId AND usage_date = :date",
            nativeQuery = true)
    int requestsOf(@Param("memberId") Long memberId, @Param("date") LocalDate date);

    @Query(value = "SELECT COALESCE(SUM(request_count + recap_count), 0) FROM ai_usage_daily WHERE usage_date = :date",
            nativeQuery = true)
    long platformCallsOn(@Param("date") LocalDate date);

    @Modifying
    @Query(value = "INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count, recap_count, tokens_used) "
            + "VALUES (:gymId, :memberId, :date, :requests, :recaps, :tokens) "
            + "ON CONFLICT (member_id, usage_date) DO UPDATE SET request_count = ai_usage_daily.request_count + EXCLUDED.request_count, "
            + "recap_count = ai_usage_daily.recap_count + EXCLUDED.recap_count, tokens_used = ai_usage_daily.tokens_used + EXCLUDED.tokens_used",
            nativeQuery = true)
    void add(@Param("gymId") Long gymId, @Param("memberId") Long memberId, @Param("date") LocalDate date,
             @Param("requests") int requests, @Param("recaps") int recaps, @Param("tokens") int tokens);

    /** [date, requests, recaps, tokens, members] per day. */
    @Query(value = "SELECT usage_date, SUM(request_count), SUM(recap_count), SUM(tokens_used), COUNT(DISTINCT member_id) "
            + "FROM ai_usage_daily WHERE usage_date BETWEEN :from AND :to GROUP BY usage_date ORDER BY usage_date",
            nativeQuery = true)
    List<Object[]> byDay(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** [gymId, gymCode, gymName, requests, recaps, tokens, members] per gym, busiest first. */
    @Query(value = "SELECT g.id, g.gym_code, g.name, SUM(u.request_count), SUM(u.recap_count), SUM(u.tokens_used), "
            + "COUNT(DISTINCT u.member_id) FROM ai_usage_daily u JOIN gyms g ON g.id = u.gym_id "
            + "WHERE u.usage_date BETWEEN :from AND :to GROUP BY g.id, g.gym_code, g.name "
            + "ORDER BY SUM(u.request_count + u.recap_count) DESC, g.id", nativeQuery = true)
    List<Object[]> byGym(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query(value = "SELECT content FROM ai_weekly_recaps WHERE member_id = :memberId AND week_start = :weekStart", nativeQuery = true)
    String recapOf(@Param("memberId") Long memberId, @Param("weekStart") LocalDate weekStart);

    @Modifying
    @Query(value = "INSERT INTO ai_weekly_recaps (gym_id, member_id, week_start, content) VALUES (:gymId, :memberId, :weekStart, :content) "
            + "ON CONFLICT (member_id, week_start) DO NOTHING", nativeQuery = true)
    int saveRecap(@Param("gymId") Long gymId, @Param("memberId") Long memberId, @Param("weekStart") LocalDate weekStart,
                  @Param("content") String content);
}
