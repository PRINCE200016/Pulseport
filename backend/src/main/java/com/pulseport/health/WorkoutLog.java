package com.pulseport.health;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    /** How hard the session felt, 1 (easy) to 5 (all out), or null (D91). */
    @Column(name = "effort")
    private Short effort;

    /** The body parts trained: the ones picked plus the parts of the exercises (D91). */
    @ElementCollection
    @CollectionTable(name = "workout_log_body_parts", joinColumns = @JoinColumn(name = "workout_log_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "body_part", nullable = false, length = 12)
    @BatchSize(size = 50)
    @Builder.Default
    private Set<BodyPart> bodyParts = new HashSet<>();

    /** The exercises done, in order (D91). */
    @ElementCollection
    @CollectionTable(name = "workout_log_exercises", joinColumns = @JoinColumn(name = "workout_log_id"))
    @OrderColumn(name = "position")
    @BatchSize(size = 50)
    @Builder.Default
    private List<LoggedExercise> exercises = new ArrayList<>();
}
