package com.pulseport.health;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/** Always queried by member id (D4). */
@Repository
public interface MemberBadgeRepository extends JpaRepository<MemberBadge, Long> {

    List<MemberBadge> findByMemberIdOrderByEarnedAtAscIdAsc(Long memberId);

    /** Race-safe award; returns 1 if the badge is new for the member. */
    @Modifying
    @Query(value = "INSERT INTO member_badges (gym_id, member_id, badge_code, earned_at) VALUES (:gymId, :memberId, :code, :earnedAt) "
            + "ON CONFLICT (member_id, badge_code) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("gymId") Long gymId, @Param("memberId") Long memberId, @Param("code") String code,
                       @Param("earnedAt") Instant earnedAt);
}
