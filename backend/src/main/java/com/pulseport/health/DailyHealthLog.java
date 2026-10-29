package com.pulseport.health;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One row per member per day (spec 7.6). Only the gym filter applies: members read their own rows
 * (D4) and staff reach them through the member's current branch (D5).
 */
@Entity
@Table(name = "daily_health_logs")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyHealthLog {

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

    @Column(name = "steps")
    private Integer steps;

    @Column(name = "sleep_start")
    private Instant sleepStart;

    @Column(name = "sleep_end")
    private Instant sleepEnd;

    @Column(name = "sleep_minutes")
    private Integer sleepMinutes;

    /** Who set the steps (M7.12): MANUAL or MOBILE_APP; phone values never replace MANUAL ones. */
    @Enumerated(EnumType.STRING)
    @Column(name = "steps_source", length = 12)
    private LogSource stepsSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "sleep_source", length = 12)
    private LogSource sleepSource;

    /** From the phone (M7.12); shown only, not used for calories. */
    @Column(name = "resting_heart_rate")
    private Short restingHeartRate;

    @Column(name = "active_calories")
    private Integer activeCalories;

    @Column(name = "water_glasses")
    private Short waterGlasses;

    /** Mood of the day, 1 (low) to 5 (great); null when not logged (D88). */
    @Column(name = "mood")
    private Short mood;

    @Column(name = "total_calories_burned", nullable = false)
    @Builder.Default
    private Integer totalCaloriesBurned = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    @Builder.Default
    private LogSource source = LogSource.MANUAL;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;
}
