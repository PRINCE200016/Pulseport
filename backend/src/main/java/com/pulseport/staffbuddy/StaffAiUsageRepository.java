package com.pulseport.staffbuddy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;

/** Staff usage counters; the user id always comes from the JWT (D38). */
@Repository
public interface StaffAiUsageRepository extends JpaRepository<StaffAiUsage, Long> {

    @Query(value = "SELECT COALESCE(MAX(request_count), 0) FROM staff_ai_usage_daily WHERE user_id = :userId AND usage_date = :day",
            nativeQuery = true)
    int usedOn(@Param("userId") Long userId, @Param("day") LocalDate day);

    /** All staff together on that date (the staff daily cap). */
    @Query(value = "SELECT COALESCE(SUM(request_count), 0) FROM staff_ai_usage_daily WHERE usage_date = :day", nativeQuery = true)
    long usedByAllStaffOn(@Param("day") LocalDate day);

    /**
     * Takes one reply from the user's daily allowance in a single statement, so parallel requests can
     * never go over the limit. Returns 1 when taken, 0 when the limit is already reached.
     */
    @Modifying
    @Query(value = "INSERT INTO staff_ai_usage_daily (user_id, gym_id, usage_date, request_count, tokens_used) "
            + "VALUES (:userId, :gymId, :day, 1, 0) ON CONFLICT (user_id, usage_date) DO UPDATE "
            + "SET request_count = staff_ai_usage_daily.request_count + 1 WHERE staff_ai_usage_daily.request_count < :limit",
            nativeQuery = true)
    int reserve(@Param("userId") Long userId, @Param("gymId") Long gymId, @Param("day") LocalDate day, @Param("limit") int limit);

    /** Gives a reserved reply back when the provider did not answer. */
    @Modifying
    @Query(value = "UPDATE staff_ai_usage_daily SET request_count = request_count - 1 "
            + "WHERE user_id = :userId AND usage_date = :day AND request_count > 0", nativeQuery = true)
    int release(@Param("userId") Long userId, @Param("day") LocalDate day);

    @Modifying
    @Query(value = "UPDATE staff_ai_usage_daily SET tokens_used = tokens_used + :tokens WHERE user_id = :userId AND usage_date = :day",
            nativeQuery = true)
    int addTokens(@Param("userId") Long userId, @Param("day") LocalDate day, @Param("tokens") int tokens);
}
