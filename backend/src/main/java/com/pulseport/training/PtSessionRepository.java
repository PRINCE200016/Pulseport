package com.pulseport.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface PtSessionRepository extends JpaRepository<PtSession, Long> {

    List<PtSession> findByMemberPackageIdOrderBySessionDateDescIdDesc(Long memberPackageId);

    @Query("SELECT s FROM PtSession s WHERE s.sessionDate >= :from AND s.sessionDate <= :to "
            + "AND (:branchId IS NULL OR s.branchId = :branchId)")
    List<PtSession> findBetween(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("branchId") Long branchId);
}
