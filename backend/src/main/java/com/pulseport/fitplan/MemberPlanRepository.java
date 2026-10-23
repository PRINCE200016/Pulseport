package com.pulseport.fitplan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberPlanRepository extends JpaRepository<MemberPlan, Long> {

    List<MemberPlan> findByMemberIdAndActiveTrueOrderByKindAsc(Long memberId);

    Optional<MemberPlan> findByMemberIdAndKindAndActiveTrue(Long memberId, PlanTemplate.Kind kind);
}
