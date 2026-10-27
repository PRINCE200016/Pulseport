package com.pulseport.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface MemberPtPackageRepository extends JpaRepository<MemberPtPackage, Long> {

    List<MemberPtPackage> findByMemberIdOrderByStartDateDescIdDesc(Long memberId);

    /**
     * The member's ACTIVE packages that end on or after {@code from} (freeze effects, D67). Native, so
     * the gym is explicit and a Branch Admin's branch filter does not hide packages of other branches.
     */
    @Query(value = "SELECT * FROM member_pt_packages WHERE gym_id = :gymId AND member_id = :memberId AND status = 'ACTIVE' "
            + "AND end_date >= :from ORDER BY id", nativeQuery = true)
    List<MemberPtPackage> findActiveEndingFrom(@Param("gymId") Long gymId, @Param("memberId") Long memberId,
                                               @Param("from") LocalDate from);

    /** Packages sold in [from, to), not cancelled; branchId narrows for the owner. */
    @Query("SELECT p FROM MemberPtPackage p WHERE p.createdAt >= :from AND p.createdAt < :to "
            + "AND p.status <> com.pulseport.training.MemberPtPackage.Status.CANCELLED "
            + "AND (:branchId IS NULL OR p.branchId = :branchId)")
    List<MemberPtPackage> findSold(@Param("from") Instant from, @Param("to") Instant to, @Param("branchId") Long branchId);
}
