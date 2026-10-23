package com.pulseport.health;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;

/** A workout of a member on a day; calories are calculated and stored at save time (spec 8.4). */
@Entity
@Table(name = "workout_logs")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkoutLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "log_date", nullable = false)
    private LocalDate logDate;

    @Column(name = "workout_type_id", nullable = false)
    private Long workoutTypeId;

    @Column(name = "duration_minutes", nullable = false)
    private Short durationMinutes;

    @Column(name = "calories_burned", nullable = false)
    private Integer caloriesBurned;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    @Builder.Default
    private LogSource source = LogSource.MANUAL;

    /** Health Connect record id of a synced exercise session (M7.12). */
    @Column(name = "external_id", length = 100)
    private String externalId;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;
}
