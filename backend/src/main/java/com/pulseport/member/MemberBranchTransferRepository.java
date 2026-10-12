package com.pulseport.member;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Queries are tenant-filtered by Hibernate; never add a gym condition by hand. */
@Repository
public interface MemberBranchTransferRepository extends JpaRepository<MemberBranchTransfer, Long> {

    /** branchId matches either side of the move. */
    @Query("SELECT t FROM MemberBranchTransfer t WHERE (:memberId IS NULL OR t.memberId = :memberId) "
            + "AND (:branchId IS NULL OR t.fromBranchId = :branchId OR t.toBranchId = :branchId)")
    Page<MemberBranchTransfer> search(@Param("memberId") Long memberId, @Param("branchId") Long branchId, Pageable pageable);
}
