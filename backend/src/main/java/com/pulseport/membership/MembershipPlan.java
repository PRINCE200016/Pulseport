package com.pulseport.membership;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A plan a gym sells to its members (spec 7.5). A Branch Admin sees the plans of their own branch
 * and the gym-wide (ALL_BRANCHES) plans, hence the branch filter also admits a NULL branch.
 */
@Entity
@Table(name = "membership_plans")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "(branch_id = :branchId OR branch_id IS NULL)")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MembershipPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    /** NULL for ALL_BRANCHES plans. */
    @Column(name = "branch_id")
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_type", nullable = false, length = 14)
    private AccessType accessType;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "duration_days", nullable = false)
    private Integer durationDays;

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /** Short line under the plan name (D47). */
    @Column(name = "description", length = 200)
    private String description;

    /** What the plan includes, one line each, at most 12 (D47). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "benefits", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private List<String> benefits = new ArrayList<>();

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;
}
