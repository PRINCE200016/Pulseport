package com.pulseport.buddy;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/** Always queried by the member's own id (D4). */
@Repository
public interface AiMessageRepository extends JpaRepository<AiMessage, Long> {

    /** Newest first; before = null for the latest page. */
    @Query("SELECT m FROM AiMessage m WHERE m.memberId = :memberId AND (:before IS NULL OR m.id < :before) ORDER BY m.id DESC")
    List<AiMessage> page(@Param("memberId") Long memberId, @Param("before") Long before, Pageable pageable);

    @Modifying
    @Query("DELETE FROM AiMessage m WHERE m.memberId = :memberId")
    int deleteByMember(@Param("memberId") Long memberId);

    /** Retention (BR-18), platform-wide from the daily job. */
    @Modifying
    @Query(value = "DELETE FROM ai_messages WHERE created_at < :cutoff", nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
