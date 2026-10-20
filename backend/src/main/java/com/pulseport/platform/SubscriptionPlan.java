package com.pulseport.platform;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "subscription_plans")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_cycle", nullable = false, length = 10)
    private BillingCycle billingCycle;

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "max_branches", nullable = false)
    @Builder.Default
    private Integer maxBranches = 1;

    @Column(name = "max_members")
    private Integer maxMembers; // null = unlimited

    @Column(name = "ai_buddy_enabled", nullable = false)
    @Builder.Default
    private Boolean aiBuddyEnabled = false;

    @Column(name = "ai_daily_limit_per_member", nullable = false)
    @Builder.Default
    private Integer aiDailyLimitPerMember = 20;

    /** Short line under the plan name (D47). */
    @Column(name = "description", length = 200)
    private String description;

    /** Phase 7 feature codes ({@link PlanFeature}) the plan includes (D48); new plans include all. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "features", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private List<String> features = new ArrayList<>(PlanFeature.allCodes());

    /** What the plan includes, one line each, at most 12 (D47). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "benefits", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private List<String> benefits = new ArrayList<>();

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
