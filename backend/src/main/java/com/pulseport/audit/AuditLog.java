package com.pulseport.audit;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

/** Immutable record of an administrative action (spec 7.7, BR-20). Rows are only ever inserted. */
@Entity
@Table(name = "audit_logs")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class AuditLog {

    public static final String SYSTEM_ACTOR = "SYSTEM";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Acting user; NULL for system actions (scheduled jobs). */
    @Column(name = "actor_user_id", updatable = false)
    private Long actorUserId;

    /** Role of the acting user, or {@link #SYSTEM_ACTOR}. */
    @Column(name = "actor_role", length = 16, updatable = false)
    private String actorRole;

    /** Gym the action concerns; NULL for platform-level actions. */
    @Column(name = "gym_id", updatable = false)
    private Long gymId;

    @Column(name = "action", nullable = false, length = 40, updatable = false)
    private String action;

    @Column(name = "target_type", length = 40, updatable = false)
    private String targetType;

    @Column(name = "target_id", updatable = false)
    private Long targetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details", columnDefinition = "jsonb", updatable = false)
    private Map<String, Object> details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
