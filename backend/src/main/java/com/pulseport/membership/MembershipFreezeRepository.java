package com.pulseport.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MembershipFreezeRepository extends JpaRepository<MembershipFreeze, Long> {

    List<MembershipFreeze> findByMemberIdOrderByStartDateDescIdDesc(Long memberId);

    List<MembershipFreeze> findByMembershipId(Long membershipId);
}
