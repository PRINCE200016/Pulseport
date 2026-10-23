package com.pulseport.whatsapp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WhatsappSendRepository extends JpaRepository<WhatsappSend, Long> {

    List<WhatsappSend> findByGymIdAndKindAndTargetIdIn(Long gymId, WhatsappKind kind, Collection<Long> targetIds);

    Optional<WhatsappSend> findByGymIdAndKindAndTargetIdAndRefKey(Long gymId, WhatsappKind kind, Long targetId, String refKey);
}
