package com.pulseport.referral;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MemberReferralRepository extends JpaRepository<MemberReferral, Long> {

    Optional<MemberReferral> findByReferredId(Long referredId);

    List<MemberReferral> findByReferrerIdOrderByCreatedAtDesc(Long referrerId);

    Page<MemberReferral> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Query("SELECT r.status, COUNT(r), COALESCE(SUM(CASE WHEN r.status = com.pulseport.referral.MemberReferral.Status.REWARDED THEN r.rewardDays ELSE 0 END), 0) "
            + "FROM MemberReferral r GROUP BY r.status")
    List<Object[]> countByStatus();

    /**
     * Rewards the referrer earned while they had no membership to add days to. Native on purpose:
     * the referral belongs to the friend's branch, which may not be the branch renewing the referrer.
     */
    @Query(value = "SELECT * FROM member_referrals WHERE referrer_id = :referrerId AND status = 'EARNED' ORDER BY id", nativeQuery = true)
    List<MemberReferral> findEarned(@Param("referrerId") Long referrerId);
}
