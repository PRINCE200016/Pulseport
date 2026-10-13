package com.pulseport.gym;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface GymSubscriptionRepository extends JpaRepository<GymSubscription, Long> {

    List<GymSubscription> findByGymIdOrderByCreatedAtDesc(Long gymId);

    Page<GymSubscription> findByGymId(Long gymId, Pageable pageable);

    List<GymSubscription> findByGymIdAndStatus(Long gymId, SubscriptionStatus status);

    List<GymSubscription> findByGymIdInAndStatus(Collection<Long> gymIds, SubscriptionStatus status);

    /** Subscription history, newest period first. */
    List<GymSubscription> findByGymIdOrderByStartDateDescIdDesc(Long gymId);

    /**
     * ACTIVE gyms whose paid-up coverage (latest end date of their ACTIVE subscriptions) falls in
     * [from, to], as [gym_id, paid_until] rows; for subscription expiry reminders (M4.2).
     */
    @Query(value = "SELECT s.gym_id, MAX(s.end_date) FROM gym_subscriptions s JOIN gyms g ON g.id = s.gym_id "
            + "WHERE s.status = 'ACTIVE' AND g.status = 'ACTIVE' GROUP BY s.gym_id "
            + "HAVING MAX(s.end_date) BETWEEN :from AND :to", nativeQuery = true)
    List<Object[]> findPaidUntilBetween(@Param("from") java.time.LocalDate from, @Param("to") java.time.LocalDate to);

    /** The ACTIVE subscription with the latest end date: the end of the gym's paid coverage. */
    Optional<GymSubscription> findFirstByGymIdAndStatusOrderByEndDateDescIdDesc(Long gymId, SubscriptionStatus status);

    /** Gyms with an ACTIVE subscription on the plan that has not ended yet. */
    @Query("SELECT DISTINCT s.gymId FROM GymSubscription s "
            + "WHERE s.planId = :planId AND s.status = :status AND s.endDate >= :today")
    List<Long> findGymIdsWithCurrentPlan(@Param("planId") Long planId,
                                         @Param("status") SubscriptionStatus status,
                                         @Param("today") LocalDate today);

    /**
     * Gyms in one of {@code gymStatuses} whose latest ACTIVE subscription ends on or before
     * {@code until}. A gym that has already renewed has a later end date and is excluded.
     */
    @Query(value = "SELECT new com.pulseport.gym.RenewalDueRow(g.id, g.gymCode, g.name, g.ownerName, g.email, g.phone, "
            + "g.status, p.id, p.name, s.endDate, s.graceEndDate) "
            + "FROM GymSubscription s, Gym g, com.pulseport.platform.SubscriptionPlan p "
            + "WHERE g.id = s.gymId AND p.id = s.planId AND s.status = :active AND g.status IN :gymStatuses "
            + "AND s.endDate <= :until "
            + "AND s.endDate = (SELECT MAX(s2.endDate) FROM GymSubscription s2 WHERE s2.gymId = s.gymId AND s2.status = :active) "
            + "ORDER BY s.endDate ASC, g.id ASC",
            countQuery = "SELECT COUNT(s) FROM GymSubscription s, Gym g "
                    + "WHERE g.id = s.gymId AND s.status = :active AND g.status IN :gymStatuses AND s.endDate <= :until "
                    + "AND s.endDate = (SELECT MAX(s2.endDate) FROM GymSubscription s2 WHERE s2.gymId = s.gymId AND s2.status = :active)")
    Page<RenewalDueRow> findRenewalsDue(@Param("active") SubscriptionStatus active,
                                        @Param("gymStatuses") Collection<GymStatus> gymStatuses,
                                        @Param("until") LocalDate until,
                                        Pageable pageable);

    /** Offline payments recorded in [from, to), excluding cancelled subscriptions. */
    @Query("SELECT COALESCE(SUM(s.amountPaid), 0) FROM GymSubscription s "
            + "WHERE s.status <> :excluded AND s.createdAt >= :from AND s.createdAt < :to")
    BigDecimal sumAmountPaid(@Param("excluded") SubscriptionStatus excluded,
                             @Param("from") Instant from,
                             @Param("to") Instant to);

    /** True if the gym has an ACTIVE subscription that has not ended by {@code today}. */
    boolean existsByGymIdAndStatusAndEndDateGreaterThanEqual(Long gymId, SubscriptionStatus status, LocalDate today);

    /** True if the gym has a non-cancelled subscription whose grace period runs to {@code today} or later. */
    boolean existsByGymIdAndStatusNotAndGraceEndDateGreaterThanEqual(Long gymId, SubscriptionStatus status,
                                                                     LocalDate today);

    /**
     * Daily job: ACTIVE subscriptions whose grace period ended before {@code today} become EXPIRED.
     * A subscription stays ACTIVE through its grace period so renewals and coverage still see it.
     */
    @Modifying
    @Query("UPDATE GymSubscription s SET s.status = :expired WHERE s.status = :active AND s.graceEndDate < :today")
    int expireLapsed(@Param("active") SubscriptionStatus active,
                     @Param("expired") SubscriptionStatus expired,
                     @Param("today") LocalDate today);

    @Query("SELECT s FROM GymSubscription s WHERE s.status = :status AND s.endDate < :today")
    List<GymSubscription> findByStatusAndEndDateBefore(@Param("status") SubscriptionStatus status,
                                                       @Param("today") LocalDate today);

    /**
     * Offline payments per calendar month in India time as [yyyy-MM, amount], for subscriptions recorded in
     * [from, to), excluding cancelled ones; months without payments are absent (M6.1, D37).
     */
    @Query(value = "SELECT to_char(created_at AT TIME ZONE 'Asia/Kolkata', 'YYYY-MM') AS month, COALESCE(SUM(amount_paid), 0) "
            + "FROM gym_subscriptions WHERE status <> 'CANCELLED' AND created_at >= :from AND created_at < :to "
            + "GROUP BY month", nativeQuery = true)
    List<Object[]> sumAmountPaidByMonth(@Param("from") Instant from, @Param("to") Instant to);
}
