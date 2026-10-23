package com.pulseport.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TrainerRepository extends JpaRepository<Trainer, Long> {

    @Query("SELECT t FROM Trainer t WHERE (:branchId IS NULL OR t.branchId = :branchId) ORDER BY t.active DESC, t.name ASC")
    List<Trainer> findForStaff(@Param("branchId") Long branchId);
}
