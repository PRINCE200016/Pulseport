package com.pulseport.classes;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GymClassRepository extends JpaRepository<GymClass, Long> {

    /** Locks the class row: bookings of its occurrences are serialised so the last spot is taken once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM GymClass c WHERE c.id = :id")
    Optional<GymClass> lockById(@Param("id") Long id);

    /** Locks a class of the gym whatever the caller's branch filter (freeze effects, D67). */
    @Query(value = "SELECT * FROM gym_classes WHERE id = :id AND gym_id = :gymId FOR UPDATE", nativeQuery = true)
    Optional<GymClass> lockOfGym(@Param("gymId") Long gymId, @Param("id") Long id);

    @Query("SELECT c FROM GymClass c WHERE (:branchId IS NULL OR c.branchId = :branchId) ORDER BY c.dayOfWeek, c.startTime, c.name")
    List<GymClass> findForStaff(@Param("branchId") Long branchId);

    @Query("SELECT c FROM GymClass c WHERE c.active = TRUE AND c.branchId IN :branchIds ORDER BY c.dayOfWeek, c.startTime, c.name")
    List<GymClass> findActiveAt(@Param("branchIds") Collection<Long> branchIds);
}
