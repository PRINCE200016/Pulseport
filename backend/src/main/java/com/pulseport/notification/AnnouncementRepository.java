package com.pulseport.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {

    /** Staff list; branchId narrows to that branch plus the gym-wide announcements. */
    @Query("SELECT a FROM Announcement a WHERE (:branchId IS NULL OR a.branchId = :branchId OR a.branchId IS NULL)")
    Page<Announcement> findForStaff(@Param("branchId") Long branchId, Pageable pageable);

    /** What a member of the branch sees: gym-wide and own-branch announcements that have not expired. */
    @Query("SELECT a FROM Announcement a WHERE a.expiresAt > :now AND (a.branchId IS NULL OR a.branchId = :branchId)")
    Page<Announcement> findActiveForBranch(@Param("branchId") Long branchId, @Param("now") Instant now, Pageable pageable);

    /**
     * One in-app ANNOUNCEMENT notification per active member of the gym, or of one branch, in a single
     * statement. The recipients come from the announcement's own gym (a native insert is outside the
     * Hibernate filters); ON CONFLICT keeps it at most once per member.
     */
    @Modifying
    @Query(value = "INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, sent_via, created_at) "
            + "SELECT u.gym_id, u.branch_id, u.id, 'ANNOUNCEMENT', :title, :message, :refKey, 'IN_APP', :createdAt FROM users u "
            + "WHERE u.gym_id = :gymId AND u.role = 'MEMBER' AND u.status = 'ACTIVE' "
            + "AND (CAST(:branchId AS BIGINT) IS NULL OR u.branch_id = CAST(:branchId AS BIGINT)) "
            + "ON CONFLICT (user_id, ref_key) DO NOTHING", nativeQuery = true)
    int notifyMembers(@Param("gymId") Long gymId, @Param("branchId") Long branchId, @Param("title") String title,
                      @Param("message") String message, @Param("refKey") String refKey, @Param("createdAt") Instant createdAt);

    @Modifying
    @Query(value = "DELETE FROM announcements WHERE expires_at < :before", nativeQuery = true)
    int deleteExpiredBefore(@Param("before") Instant before);
}
