package com.pulseport.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/** Always queried by the recipient's user id. */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUserId(Long userId, Pageable pageable);

    Page<Notification> findByUserIdAndReadFalse(Long userId, Pageable pageable);

    long countByUserIdAndReadFalse(Long userId);

    /**
     * Inserts unless the user already has a notification with this ref_key; returns 1 if inserted.
     * Race-safe: two job runs or requests cannot both create it (native: ON CONFLICT DO NOTHING).
     */
    @Modifying
    @Query(value = "INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, sent_via, created_at) "
            + "VALUES (:gymId, :branchId, :userId, :type, :title, :message, :refKey, :sentVia, :createdAt) "
            + "ON CONFLICT (user_id, ref_key) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("gymId") Long gymId, @Param("branchId") Long branchId, @Param("userId") Long userId,
                       @Param("type") String type, @Param("title") String title, @Param("message") String message,
                       @Param("refKey") String refKey, @Param("sentVia") String sentVia, @Param("createdAt") Instant createdAt);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true, n.readAt = :now WHERE n.userId = :userId AND n.read = false")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);
}
