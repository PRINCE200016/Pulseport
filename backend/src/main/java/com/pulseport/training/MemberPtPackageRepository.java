package com.pulseport.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface MemberPtPackageRepository extends JpaRepository<MemberPtPackage, Long> {

    List<MemberPtPackage> findByMemberIdOrderByStartDateDescIdDesc(Long memberId);

    /** Packages sold in [from, to), not cancelled; branchId narrows for the owner. */
    @Query("SELECT p FROM MemberPtPackage p WHERE p.createdAt >= :from AND p.createdAt < :to "
            + "AND p.status <> com.pulseport.training.MemberPtPackage.Status.CANCELLED "
            + "AND (:branchId IS NULL OR p.branchId = :branchId)")
    List<MemberPtPackage> findSold(@Param("from") Instant from, @Param("to") Instant to, @Param("branchId") Long branchId);
}
