package com.pulseport.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FreezePtShiftRepository extends JpaRepository<FreezePtShift, Long> {

    @Query(value = "SELECT * FROM membership_freeze_pt_shifts WHERE gym_id = :gymId AND freeze_id = :freezeId ORDER BY id",
            nativeQuery = true)
    List<FreezePtShift> findOfFreeze(@Param("gymId") Long gymId, @Param("freezeId") Long freezeId);
}
