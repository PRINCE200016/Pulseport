package com.pulseport.health;

import org.springframework.data.jpa.repository.JpaRepository;

/** The platform exercise catalogue (D91); not tenant data. */
public interface ExerciseRepository extends JpaRepository<Exercise, Long> {
}
