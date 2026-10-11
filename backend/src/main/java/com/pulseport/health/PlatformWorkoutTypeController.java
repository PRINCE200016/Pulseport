package com.pulseport.health;

import com.pulseport.common.ApiResponse;
import com.pulseport.health.dto.WorkoutTypeDto;
import com.pulseport.health.dto.WorkoutTypeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/platform/workout-types")
@RequiredArgsConstructor
@Tag(name = "Platform - workout types", description = "Master list of workout types and MET values")
public class PlatformWorkoutTypeController {

    private final WorkoutTypeService workoutTypeService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "List workout types", description = "All types, active and inactive, by name.")
    public ApiResponse<List<WorkoutTypeDto>> list() {
        return ApiResponse.success(workoutTypeService.all());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Create a workout type", description = "409 DUPLICATE for a name already used (case-insensitive).")
    public ApiResponse<WorkoutTypeDto> create(@Valid @RequestBody WorkoutTypeRequest request) {
        return ApiResponse.success(workoutTypeService.create(request), "Workout type created");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Update a workout type",
            description = "Name, MET value and active flag. Calories of workouts already saved are not recalculated.")
    public ApiResponse<WorkoutTypeDto> update(@PathVariable Long id, @Valid @RequestBody WorkoutTypeRequest request) {
        return ApiResponse.success(workoutTypeService.update(id, request), "Workout type updated");
    }
}
