package com.pulseport.audit;

import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * Writes audit rows. Joins the caller's transaction, so an audit row is committed if and only if
 * the audited change is committed. The actor comes from {@link TenantContext}; without one the
 * action is recorded as {@link AuditLog#SYSTEM_ACTOR} (scheduled jobs).
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    @Transactional
    public AuditLog record(String action, String targetType, Long targetId, Long gymId, Map<String, Object> details) {
        TenantContext.TenantData actor = TenantContext.get();
        boolean system = actor == null || actor.role() == null;

        return auditLogRepository.save(AuditLog.builder()
                .actorUserId(system ? null : actor.userId())
                .actorRole(system ? AuditLog.SYSTEM_ACTOR : actor.role().name())
                .gymId(gymId)
                .action(action)
                .targetType(targetType)
                .targetId(targetId)
                .details(details == null || details.isEmpty() ? null : details)
                .createdAt(Instant.now(clock))
                .build());
    }
}
