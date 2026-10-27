package com.pulseport.membership;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One membership period of a member (spec 7.5); fees are paid offline and only recorded.
 *
 * <p>Only the gym filter applies. A Branch Admin sees memberships through the member's CURRENT
 * branch (D5): queries join users (branch-filtered) or load the member through ScopedMembers, so a
 * transferred member's whole history moves with them. branch_id records where it was sold.</p>
 */
@Entity
@Table(name = "member_memberships")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberMembership {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    @Builder.Default
    private MembershipStatus status = MembershipStatus.ACTIVE;

    @Column(name = "amount", precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "notes")
    private String notes;

    /** How it was paid (D70); null when nothing was paid or recorded before D70. */
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", length = 10)
    private PaymentMode paymentMode;

    /** The gym's receipt number for the payment (D70), unique per gym; null without a payment. */
    @Column(name = "receipt_no", length = 20)
    private String receiptNo;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason")
    private String cancelReason;
}
