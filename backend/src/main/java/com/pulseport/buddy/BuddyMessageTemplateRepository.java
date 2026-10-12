package com.pulseport.buddy;

import com.pulseport.member.BuddyLanguage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BuddyMessageTemplateRepository extends JpaRepository<BuddyMessageTemplate, Long>,
        JpaSpecificationExecutor<BuddyMessageTemplate> {

    List<BuddyMessageTemplate> findByCategoryAndLanguageAndActiveTrueOrderByIdAsc(BuddyCategory category, BuddyLanguage language);
}
