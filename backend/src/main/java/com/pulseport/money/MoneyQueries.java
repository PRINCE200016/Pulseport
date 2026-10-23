package com.pulseport.money;

import com.pulseport.membership.MemberMembership;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/** Read-only membership sales for the money dashboard (M7.10); tenant-filtered by Hibernate. */
public interface MoneyQueries extends Repository<MemberMembership, Long> {

    /** [createdAt, amount, branchId, planId] of non-cancelled memberships recorded in [from, to). */
    @Query("SELECT m.createdAt, m.amount, m.branchId, m.planId FROM MemberMembership m "
            + "WHERE m.status <> com.pulseport.membership.MembershipStatus.CANCELLED AND m.createdAt >= :from AND m.createdAt < :to "
            + "AND (:branchId IS NULL OR m.branchId = :branchId)")
    List<Object[]> membershipSales(@Param("from") Instant from, @Param("to") Instant to, @Param("branchId") Long branchId);
}
