package com.pulseport.training;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

/** A PT package a freeze moved, and how (Round 1 #5, D67), so an early unfreeze moves exactly it back. */
@Entity
@Table(name = "membership_freeze_pt_shifts")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FreezePtShift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "freeze_id", nullable = false)
    private Long freezeId;

    @Column(name = "member_pt_package_id", nullable = false)
    private Long memberPtPackageId;

    /** The whole package moved (it started on or after the freeze start), not only its end. */
    @Column(name = "start_moved", nullable = false)
    private boolean startMoved;

    @Column(name = "days", nullable = false)
    private int days;
}
