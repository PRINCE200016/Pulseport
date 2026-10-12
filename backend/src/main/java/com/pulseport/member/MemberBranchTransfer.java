package com.pulseport.member;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;

/** One move of a member to another branch of the same gym (spec 4.7, BR-08). Never updated. */
@Entity
@Table(name = "member_branch_transfers")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberBranchTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "from_branch_id", nullable = false)
    private Long fromBranchId;

    @Column(name = "to_branch_id", nullable = false)
    private Long toBranchId;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Column(name = "transferred_by")
    private Long transferredBy;

    @Column(name = "transferred_at", nullable = false)
    @Builder.Default
    private Instant transferredAt = Instant.now();
}
