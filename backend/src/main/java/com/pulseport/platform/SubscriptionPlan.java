package com.pulseport.platform;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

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

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
