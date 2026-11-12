package com.pulseport.gym;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BranchRepository extends JpaRepository<Branch, Long> {

    List<Branch> findByGymId(Long gymId);

    long countByGymId(Long gymId);

    long countByGymIdAndStatus(Long gymId, BranchStatus status);

    /** [gymId, branches] for the Platform Admin gym list (D96). */
    @org.springframework.data.jpa.repository.Query("SELECT b.gymId, COUNT(b) FROM Branch b WHERE b.gymId IN :gymIds GROUP BY b.gymId")
    List<Object[]> countByGymIds(@org.springframework.data.repository.query.Param("gymIds") java.util.Collection<Long> gymIds);

    Optional<Branch> findByMemberQrToken(String memberQrToken);

    Optional<Branch> findByCheckinToken(String checkinToken);

    Optional<Branch> findByBranchCode(String branchCode);

    /** Tenant-filtered by the Hibernate gym filter; never add a gym condition by hand. */
    Page<Branch> findByStatus(BranchStatus status, Pageable pageable);
}
