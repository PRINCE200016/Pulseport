package com.pulseport.gym;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public interface GymRepository extends JpaRepository<Gym, Long>, JpaSpecificationExecutor<Gym> {

    Optional<Gym> findByGymCode(String gymCode);

    /** Gyms that registered with this gym's referral code (W2). */
    long countByReferredByGymId(Long gymId);

    /** Row-locked read used by GymStatusService so concurrent status changes are serialised. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM Gym g WHERE g.id = :id")
    Optional<Gym> findByIdForUpdate(@Param("id") Long id);

    /** ACTIVE or GRACE gyms where nobody has logged in since the given instant (native: no filters). */
    @Query(value = "SELECT COUNT(*) FROM gyms g WHERE g.status IN ('ACTIVE', 'GRACE') AND NOT EXISTS "
            + "(SELECT 1 FROM users u WHERE u.gym_id = g.id AND u.last_login_at >= :since)", nativeQuery = true)
    long countInactiveSince(@Param("since") java.time.Instant since);

    /** The same gyms as [id, gym_code, name, last login or null], longest inactive first, at most :limit. */
    @Query(value = "SELECT g.id, g.gym_code, g.name, (SELECT MAX(u.last_login_at) FROM users u WHERE u.gym_id = g.id) AS last_login "
            + "FROM gyms g WHERE g.status IN ('ACTIVE', 'GRACE') AND NOT EXISTS "
            + "(SELECT 1 FROM users u WHERE u.gym_id = g.id AND u.last_login_at >= :since) "
            + "ORDER BY last_login ASC NULLS FIRST, g.id LIMIT :limit", nativeQuery = true)
    List<Object[]> findInactiveSince(@Param("since") java.time.Instant since, @Param("limit") int limit);

    /** ACTIVE gyms with the monthly report on whose last handled month is not {@code month} (D84). */
    @Query("SELECT g FROM Gym g WHERE g.status = com.pulseport.gym.GymStatus.ACTIVE AND g.monthlyReportEnabled = true "
            + "AND (g.monthlyReportSentFor IS NULL OR g.monthlyReportSentFor <> :month) ORDER BY g.id")
    List<Gym> findMonthlyReportCandidates(@Param("month") String month);

    /** Gyms in a status, oldest first (the member reports job, D97). */
    List<Gym> findByStatusOrderByIdAsc(GymStatus status);

    /**
     * Gyms in {@code status} that have subscriptions but no ACTIVE one ending on or after
     * {@code today}: their paid coverage is over (daily job, ACTIVE to GRACE).
     */
    @Query("SELECT g.id FROM Gym g WHERE g.status = :status "
            + "AND EXISTS (SELECT s.id FROM GymSubscription s WHERE s.gymId = g.id AND s.status <> :cancelled) "
            + "AND NOT EXISTS (SELECT s.id FROM GymSubscription s WHERE s.gymId = g.id "
            + "AND s.status = :active AND s.endDate >= :today) ORDER BY g.id")
    List<Long> findIdsWithCoverageEnded(@Param("status") GymStatus status,
                                        @Param("active") SubscriptionStatus active,
                                        @Param("cancelled") SubscriptionStatus cancelled,
                                        @Param("today") LocalDate today);

    /**
     * Gyms in {@code status} that have subscriptions but none whose grace period runs to
     * {@code today} or later (daily job, GRACE to BLOCKED).
     */
    @Query("SELECT g.id FROM Gym g WHERE g.status = :status "
            + "AND EXISTS (SELECT s.id FROM GymSubscription s WHERE s.gymId = g.id AND s.status <> :cancelled) "
            + "AND NOT EXISTS (SELECT s.id FROM GymSubscription s WHERE s.gymId = g.id "
            + "AND s.status <> :cancelled AND s.graceEndDate >= :today) ORDER BY g.id")
    List<Long> findIdsWithGraceEnded(@Param("status") GymStatus status,
                                     @Param("cancelled") SubscriptionStatus cancelled,
                                     @Param("today") LocalDate today);

    /** Gyms in {@code status} without any non-cancelled subscription, newest first (daily job warning). */
    @Query("SELECT g.id FROM Gym g WHERE g.status = :status "
            + "AND NOT EXISTS (SELECT s.id FROM GymSubscription s WHERE s.gymId = g.id AND s.status <> :cancelled) "
            + "ORDER BY g.id DESC")
    List<Long> findIdsWithoutSubscription(@Param("status") GymStatus status,
                                          @Param("cancelled") SubscriptionStatus cancelled);

    @Query("SELECT g.status, COUNT(g) FROM Gym g GROUP BY g.status")
    List<Object[]> countByStatus();

    boolean existsByStatus(GymStatus status);

    /** DELETION_SCHEDULED gyms scheduled at or before {@code cutoff} (retention over), oldest first (daily job). */
    @Query("SELECT g.id FROM Gym g WHERE g.status = com.pulseport.gym.GymStatus.DELETION_SCHEDULED "
            + "AND g.deletionScheduledAt <= :cutoff ORDER BY g.deletionScheduledAt, g.id")
    List<Long> findIdsDueForDeletion(@Param("cutoff") java.time.Instant cutoff);

    /** DELETED gyms whose data was not fully purged yet (an interrupted purge), oldest first. */
    @Query("SELECT g.id FROM Gym g WHERE g.status = com.pulseport.gym.GymStatus.DELETED AND g.purgedAt IS NULL ORDER BY g.id")
    List<Long> findIdsAwaitingPurge();

    /** Filters for the Platform Admin gym list; null or blank values are ignored. */
    static Specification<Gym> filter(GymStatus status, String city, String search) {
        Specification<Gym> spec = Specification.where(null);
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (city != null && !city.isBlank()) {
            String value = city.trim().toLowerCase(Locale.ROOT);
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.get("city")), value));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern, '\\'),
                    cb.like(cb.lower(root.get("ownerName")), pattern, '\\'),
                    cb.like(cb.lower(root.get("email")), pattern, '\\'),
                    cb.like(cb.lower(cb.coalesce(root.get("gymCode"), "")), pattern, '\\'),
                    cb.like(cb.lower(cb.coalesce(root.get("city"), "")), pattern, '\\'),
                    cb.like(root.get("phone"), pattern, '\\')));
        }
        return spec;
    }

    /** ACTIVE members across all gyms that are customers or were (every status except DELETED and REJECTED). */
    @Query(value = "SELECT COUNT(*) FROM users u JOIN gyms g ON g.id = u.gym_id WHERE u.role = 'MEMBER' AND u.status = 'ACTIVE' "
            + "AND g.status NOT IN ('DELETED', 'REJECTED')", nativeQuery = true)
    long countActiveMembersAcrossGyms();
}
