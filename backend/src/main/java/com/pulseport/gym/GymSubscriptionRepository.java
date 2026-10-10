package com.pulseport.gym;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface GymSubscriptionRepository extends JpaRepository<GymSubscription, Long> {

    List<GymSubscription> findByGymIdOrderByCreatedAtDesc(Long gymId);

    Page<GymSubscription> findByGymId(Long gymId, Pageable pageable);

    /** Subscription history, newest period first. */
    List<GymSubscription> findByGymIdOrderByStartDateDescIdDesc(Long gymId);

    /** The ACTIVE subscription with the latest end date: the end of the gym's paid coverage. */
    Optional<GymSubscription> findFirstByGymIdAndStatusOrderByEndDateDescIdDesc(Long gymId, SubscriptionStatus status);

    /** Gyms with an ACTIVE subscription on the plan that has not ended yet. */
    @Query("SELECT DISTINCT s.gymId FROM GymSubscription s "
            + "WHERE s.planId = :planId AND s.status = :status AND s.endDate >= :today")
    List<Long> findGymIdsWithCurrentPlan(@Param("planId") Long planId,
                                         @Param("status") SubscriptionStatus status,
                                         @Param("today") LocalDate today);

    @Query("SELECT s FROM GymSubscription s WHERE s.status = :status AND s.endDate < :today")
    List<GymSubscription> findByStatusAndEndDateBefore(@Param("status") SubscriptionStatus status,
                                                       @Param("today") LocalDate today);
}
