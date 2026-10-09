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

    Optional<GymSubscription> findFirstByGymIdAndStatusOrderByCreatedAtDesc(Long gymId, String status);

    @Query("SELECT s FROM GymSubscription s WHERE s.status = 'ACTIVE' AND s.endDate < :today")
    List<GymSubscription> findExpiredActiveSubscriptions(@Param("today") LocalDate today);

    @Query("SELECT s FROM GymSubscription s WHERE s.status = 'ACTIVE' AND s.graceEndDate < :today")
    List<GymSubscription> findExpiredGraceSubscriptions(@Param("today") LocalDate today);
}
