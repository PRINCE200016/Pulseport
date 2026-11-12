package com.pulseport.health;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** An exercise of a logged session (D91); sets, reps and weight are optional. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LoggedExercise {

    @Column(name = "exercise_id", nullable = false)
    private Long exerciseId;

    @Column(name = "sets")
    private Short sets;

    @Column(name = "reps")
    private Short reps;

    @Column(name = "weight_kg", precision = 5, scale = 1)
    private BigDecimal weightKg;
}
