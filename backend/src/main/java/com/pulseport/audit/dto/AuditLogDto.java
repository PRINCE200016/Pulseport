package com.pulseport.audit.dto;

import java.time.Instant;
import java.util.Map;

/** One audit entry with the actor and gym names resolved for display. */
public record AuditLogDto(
        Long id,
        Instant createdAt,
        String action,
        Long actorUserId,
        String actorRole,
        String actorName,
        Long gymId,
        String gymName,
        String targetType,
        Long targetId,
        Map<String, Object> details
) {}
