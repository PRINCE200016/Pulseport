package com.pulseport.membership;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;

/** One freeze of a membership (M7.4): [startDate, endDate] are frozen days; endedEarlyOn when stopped early. */
@Entity
@Table(name = "membership_freezes")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MembershipFreeze {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "membership_id", nullable = false)
    private Long membershipId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "days", nullable = false)
    private Integer days;

    @Column(name = "days_returned", nullable = false)
    @Builder.Default
    private Integer daysReturned = 0;

    @Column(name = "reason", nullable = false, length = 200)
    private String reason;

    @Column(name = "ended_early_on")
    private LocalDate endedEarlyOn;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    /** True when the member is frozen on that date. */
    public boolean covers(LocalDate date) {
        LocalDate last = endedEarlyOn != null ? endedEarlyOn.minusDays(1) : endDate;
        return !date.isBefore(startDate) && !date.isAfter(last);
    }
}
