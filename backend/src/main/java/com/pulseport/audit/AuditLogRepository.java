package com.pulseport.audit;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    List<AuditLog> findByTargetTypeAndTargetIdOrderByIdAsc(String targetType, Long targetId);

    /** Filters for the Platform Admin audit log; null values are ignored. {@code to} is exclusive. */
    static Specification<AuditLog> filter(Long gymId, String action, Instant from, Instant to) {
        Specification<AuditLog> spec = Specification.where(null);
        if (gymId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("gymId"), gymId));
        }
        if (action != null && !action.isBlank()) {
            String value = action.trim().toUpperCase(Locale.ROOT);
            spec = spec.and((root, query, cb) -> cb.equal(root.get("action"), value));
        }
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("createdAt"), to));
        }
        return spec;
    }
}
