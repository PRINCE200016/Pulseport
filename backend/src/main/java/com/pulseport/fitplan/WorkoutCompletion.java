package com.pulseport.fitplan;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;

/** The member did the day's workout of their plan (D78). One a day. */
@Entity
@Table(name = "workout_completions")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkoutCompletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "member_plan_id", nullable = false)
    private Long memberPlanId;

    @Column(name = "done_date", nullable = false)
    private LocalDate doneDate;

    @Column(name = "day_index", nullable = false)
    private short dayIndex;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
