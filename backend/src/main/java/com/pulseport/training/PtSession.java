package com.pulseport.training;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;

/** One personal training session taken from a member's package (M7.5). */
@Entity
@Table(name = "pt_sessions")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PtSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "member_package_id", nullable = false)
    private Long memberPackageId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "trainer_id")
    private Long trainerId;

    @Column(name = "session_date", nullable = false)
    private LocalDate sessionDate;

    @Column(name = "note", length = 200)
    private String note;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
