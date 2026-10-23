package com.pulseport.staffattendance;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A staff member of a branch (M7.9): a branch admin or trainer (optionally linked to their account
 * or trainer record) or other staff by name. The Gym Owner sets the monthly salary.
 */
@Entity
@Table(name = "staff_members")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffMember {

    public enum Type { BRANCH_ADMIN, TRAINER, RECEPTION, CLEANING, OTHER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "staff_type", nullable = false, length = 15)
    private Type staffType;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "trainer_id")
    private Long trainerId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "phone", length = 10)
    private String phone;

    @Column(name = "monthly_salary", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal monthlySalary = BigDecimal.ZERO;

    /** ISO day of week (1 = Monday) that is a paid day off, or null. */
    @Column(name = "weekly_off")
    private Short weeklyOff;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
