package com.pulseport.buddy;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/** Always queried by member id (D4). */
@Repository
public interface AiMessageRepository extends JpaRepository<AiMessage, Long> {

    /** Newest first. */
    Page<AiMessage> findByMemberIdOrderByCreatedAtDescIdDesc(Long memberId, Pageable pageable);

    @Modifying
    @Query("DELETE FROM AiMessage m WHERE m.memberId = :memberId")
    int deleteByMember(@Param("memberId") Long memberId);

    /** Retention (daily job): platform-wide, so it runs without a tenant. */
    @Modifying
    @Query(value = "DELETE FROM ai_messages WHERE created_at < :cutoff", nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
