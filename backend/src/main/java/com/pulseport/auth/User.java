package com.pulseport.auth;

import com.pulseport.security.Role;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

@Entity
@Table(name = "users")
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "gymId", type = Long.class))
@FilterDef(name = "branchFilter", parameters = @ParamDef(name = "branchId", type = Long.class))
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id")
    private Long gymId;

    @Column(name = "branch_id")
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    private Role role; // PLATFORM_ADMIN, GYM_OWNER, BRANCH_ADMIN, MEMBER

    @Column(name = "user_code", unique = true, length = 20)
    private String userCode;

    /** The member's referral code (M7.8), created on first use. */
    @Column(name = "referral_code", unique = true, length = 12)
    private String referralCode;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    /** Null only for a Branch Admin created without one (D80). */
    @Column(name = "email", length = 160)
    private String email;

    /** Branch Admin staff ID for sign-in, e.g. GYM0001-B02-M1 (D80); null for other roles. */
    @Column(name = "staff_code", unique = true, length = 30)
    private String staffCode;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "status", nullable = false, length = 10)
    @Builder.Default
    private String status = "PENDING"; // PENDING, ACTIVE, REJECTED, INACTIVE

    @Column(name = "must_change_password", nullable = false)
    @Builder.Default
    private Boolean mustChangePassword = false;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "ui_language", length = 10)
    @Builder.Default
    private String uiLanguage = "en";

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    /** Set when an approved deletion request removed the member's personal data (M6.2). */
    @Column(name = "anonymized_at")
    private Instant anonymizedAt;
}
