package com.pulseport.fitplan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlanTemplateRepository extends JpaRepository<PlanTemplate, Long> {

    List<PlanTemplate> findByKindOrderByActiveDescNameAsc(PlanTemplate.Kind kind);

    List<PlanTemplate> findAllByOrderByKindAscActiveDescNameAsc();
}
