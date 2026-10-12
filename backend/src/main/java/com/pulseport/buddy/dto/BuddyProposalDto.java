package com.pulseport.buddy.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/**
 * Log values Pulse Buddy found in a message (spec 9.9). Only a proposal: nothing is saved until the
 * member confirms through PUT /me/logs/daily/{date} and POST /me/workouts. Every value is already
 * inside the normal log ranges; null means "not mentioned".
 */
public record BuddyProposalDto(LocalDate date, Integer steps, Integer sleepMinutes, Integer waterGlasses,
                               List<Workout> workouts) {

    @Schema(name = "BuddyProposalWorkout")
    public record Workout(Long workoutTypeId, String name, int minutes) {}
}
