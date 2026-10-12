package com.pulseport.buddy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BuddyMessageTemplateRepository extends JpaRepository<BuddyMessageTemplate, Long> {

    List<BuddyMessageTemplate> findByCategoryAndActiveTrueOrderByIdAsc(BuddyTemplateCategory category);

    List<BuddyMessageTemplate> findAllByOrderByCategoryAscLanguageAscIdAsc();
}
