package com.pulseport.gym;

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

    /** Subscription history, newest period first. */
    List<GymSubscription> findByGymIdOrderByStartDateDescIdDesc(Long gymId);

    /** The ACTIVE subscription with the latest end date: the end of the gym's paid coverage. */
    Optional<GymSubscription> findFirstByGymIdAndStatusOrderByEndDateDescIdDesc(Long gymId, SubscriptionStatus status);

    @Query("SELECT s FROM GymSubscription s WHERE s.status = :status AND s.endDate < :today")
    List<GymSubscription> findByStatusAndEndDateBefore(@Param("status") SubscriptionStatus status,
                                                       @Param("today") LocalDate today);
}
