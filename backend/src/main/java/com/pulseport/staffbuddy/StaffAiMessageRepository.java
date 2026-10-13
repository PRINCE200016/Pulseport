package com.pulseport.staffbuddy;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/** Always queried by the staff user's id (D38). */
@Repository
public interface StaffAiMessageRepository extends JpaRepository<StaffAiMessage, Long> {

    /** Newest first. */
    Page<StaffAiMessage> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    @Modifying
    @Query("DELETE FROM StaffAiMessage m WHERE m.userId = :userId")
    int deleteByUser(@Param("userId") Long userId);

    /** Retention (daily job): platform-wide. */
    @Modifying
    @Query(value = "DELETE FROM staff_ai_messages WHERE created_at < :cutoff", nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
