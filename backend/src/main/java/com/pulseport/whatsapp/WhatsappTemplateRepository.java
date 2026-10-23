package com.pulseport.whatsapp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WhatsappTemplateRepository extends JpaRepository<WhatsappTemplate, Long> {

    List<WhatsappTemplate> findByGymId(Long gymId);

    Optional<WhatsappTemplate> findByGymIdAndKindAndLanguage(Long gymId, WhatsappKind kind, TemplateLanguage language);
}
