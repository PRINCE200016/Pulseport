package com.pulseport.staffattendance;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;

/** One day of a staff member (M7.9): present with check-in/out times, a half day or leave. */
@Entity
@Table(name = "staff_attendance")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffAttendance {

    public enum Status { PRESENT, HALF_DAY, PAID_LEAVE, UNPAID_LEAVE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "staff_id", nullable = false)
    private Long staffId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private Status status;

    @Column(name = "check_in")
    private Instant checkIn;

    @Column(name = "check_out")
    private Instant checkOut;

    @Column(name = "note", length = 200)
    private String note;

    @Column(name = "recorded_by")
    private Long recordedBy;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
