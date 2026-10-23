package com.pulseport.classes;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;

/** A member's booking of one dated class occurrence (M7.6). */
@Entity
@Table(name = "class_bookings")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClassBooking {

    public enum Status { BOOKED, WAITLISTED, CANCELLED, ATTENDED, NO_SHOW }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "class_date", nullable = false)
    private LocalDate classDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private Status status;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    /** Holds a place in the class (booked, attended or no-show), as opposed to waitlisted or cancelled. */
    public boolean holdsSpot() {
        return status == Status.BOOKED || status == Status.ATTENDED || status == Status.NO_SHOW;
    }
}
