package com.pulseport.fitplan;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** A reusable workout or diet plan of the gym (M7.7). */
@Entity
@Table(name = "plan_templates")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlanTemplate {

    public enum Kind { WORKOUT, DIET }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private Kind kind;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "description", length = 300)
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "workout", columnDefinition = "jsonb")
    private PlanContent.Workout workout;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "diet", columnDefinition = "jsonb")
    private PlanContent.Diet diet;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
