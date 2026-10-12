package com.pulseport.member;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/** Queries are tenant-filtered by Hibernate; never add a gym or branch condition by hand. */
@Repository
public interface MemberProfileRepository extends JpaRepository<MemberProfile, Long> {

    /** Members with a streak and no daily log on or after {@code since} (daily streak reset). */
    @Query("SELECT p.userId FROM MemberProfile p WHERE p.currentStreak > 0 AND NOT EXISTS "
            + "(SELECT 1 FROM DailyHealthLog l WHERE l.memberId = p.userId AND l.logDate >= :since) ORDER BY p.userId")
    List<Long> findStreakHoldersWithoutLogSince(@Param("since") LocalDate since);
}
