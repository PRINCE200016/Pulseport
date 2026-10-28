package com.pulseport.gym;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

@Entity
@Table(name = "gyms")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Gym {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_code", unique = true, length = 12)
    private String gymCode;

    /**
     * The next receipt number (D70). Read-only here: only ReceiptNumbers changes it, with an UPDATE that
     * locks the row, so saving a Gym loaded earlier can never write back a stale value.
     */
    @Column(name = "next_receipt_no", nullable = false, insertable = false, updatable = false)
    @ColumnDefault("1")
    private Long nextReceiptNo;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "owner_name", nullable = false, length = 120)
    private String ownerName;

    @Column(name = "email", nullable = false, length = 160)
    private String email;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "timezone", nullable = false, length = 40)
    @Builder.Default
    private String timezone = "Asia/Kolkata";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private GymStatus status = GymStatus.PENDING;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "blocked_at")
    private Instant blockedAt;

    @Column(name = "deletion_scheduled_at")
    private Instant deletionScheduledAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** When the hard delete removed every tenant row; null while a DELETED gym still has data (M6.2). */
    @Column(name = "purged_at")
    private Instant purgedAt;

    /** HTTPS URL of the gym logo in external image storage (M6.3); null when the gym has none. */
    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    /** The gym whose code or link brought this gym to PulsePort (W2); null when none. */
    @Column(name = "referred_by_gym_id")
    private Long referredByGymId;

    /** Bonus days a member earns for each friend they refer who is approved (M7.8); 0 = off. */
    @Builder.Default
    @Column(name = "referral_reward_days", nullable = false)
    private Integer referralRewardDays = 0;

    /** The owner gets the monthly report email (D84); on by default. */
    @Builder.Default
    @Column(name = "monthly_report_enabled", nullable = false)
    private Boolean monthlyReportEnabled = true;

    /** The last month (YYYY-MM) the monthly report was handled for, so it goes out once (D84). */
    @Column(name = "monthly_report_sent_for", length = 7)
    private String monthlyReportSentFor;
}
