package com.pulseport.membership;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Queries are tenant-filtered by Hibernate; never add a gym or branch condition by hand. */
@Repository
public interface MembershipPlanRepository extends JpaRepository<MembershipPlan, Long>, JpaSpecificationExecutor<MembershipPlan> {

    /**
     * Active plans valid at one branch, for the public welcome page a branch QR opens (W1). The only
     * exception to the rule above: that page has no signed-in user, so the gym comes from the QR token.
     */
    @Query("SELECT p FROM MembershipPlan p WHERE p.gymId = :gymId AND p.active = true "
            + "AND (p.branchId IS NULL OR p.branchId = :branchId) ORDER BY p.durationDays, p.price, p.id")
    List<MembershipPlan> findPublicPlans(@Param("gymId") Long gymId, @Param("branchId") Long branchId);
}
