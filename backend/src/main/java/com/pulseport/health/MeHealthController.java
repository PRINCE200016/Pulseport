package com.pulseport.health;

import com.pulseport.buddy.BuddyTemplateService;
import com.pulseport.common.ApiResponse;
import com.pulseport.health.dto.DailyLogRequest;
import com.pulseport.health.dto.DayLogDto;
import com.pulseport.health.dto.ProgressDto;
import com.pulseport.health.dto.WeightDto;
import com.pulseport.health.dto.WeightRequest;
import com.pulseport.health.dto.WorkoutDto;
import com.pulseport.health.dto.WorkoutRequest;
import com.pulseport.health.dto.WorkoutUpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Member - health", description = "The member's daily log, workouts, weights and progress")
public class MeHealthController {

    private final MemberHealthService memberHealthService;
    private final BuddyTemplateService buddyTemplateService;

    @GetMapping("/logs/daily")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My day", description = "Steps, sleep, water, workouts and estimated calories of a date (today by default).")
    public ApiResponse<DayLogDto> day(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(memberHealthService.day(date != null ? date : memberToday()));
    }

    @PutMapping("/logs/daily/{date}")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Save my day",
            description = "Upsert of steps, sleep and water; null clears a value. Only the last 7 days (D18); needs health-data "
                    + "consent (422 CONSENT_REQUIRED). Recalculates the day's calories. buddyReaction: the Buddy's reaction (template).")
    public ApiResponse<DayLogDto> saveDay(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                          @Valid @RequestBody DailyLogRequest request) {
        DayLogDto saved = memberHealthService.saveDay(date, request);
        return ApiResponse.success(saved.withBuddyReaction(buddyTemplateService.logReaction(date, null)), "Saved");
    }

    @PostMapping("/workouts")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Add a workout",
            description = "Calories are calculated from the MET value and the weight on that day. buddyReaction: the Buddy's reaction.")
    public ApiResponse<WorkoutDto> addWorkout(@Valid @RequestBody WorkoutRequest request) {
        WorkoutDto saved = memberHealthService.addWorkout(request);
        return ApiResponse.success(saved.withBuddyReaction(buddyTemplateService.logReaction(saved.date(), saved.durationMinutes())),
                "Workout added");
    }

    @PutMapping("/workouts/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Change a workout", description = "Type and duration; the date stays. 404 for another member's workout.")
    public ApiResponse<WorkoutDto> updateWorkout(@PathVariable Long id, @Valid @RequestBody WorkoutUpdateRequest request) {
        return ApiResponse.success(memberHealthService.updateWorkout(id, request), "Workout updated");
    }

    @DeleteMapping("/workouts/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Delete a workout", description = "Only within the last 7 days. Recalculates the day's calories.")
    public ApiResponse<Void> deleteWorkout(@PathVariable Long id) {
        memberHealthService.deleteWorkout(id);
        return ApiResponse.success(null, "Workout deleted");
    }

    @GetMapping("/weights")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My weights", description = "Oldest first; default the last 90 days; at most one year.")
    public ApiResponse<List<WeightDto>> weights(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success(memberHealthService.weights(from, to));
    }

    @PostMapping("/weights")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Log my weight",
            description = "One weight per day (a second entry replaces it); only the last 7 days. Recalculates step calories "
                    + "of the editable days from that date.")
    public ApiResponse<WeightDto> saveWeight(@Valid @RequestBody WeightRequest request) {
        return ApiResponse.success(memberHealthService.saveWeight(request), "Weight saved");
    }

    @GetMapping("/progress")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My progress", description = "range=week (7 days), month (30) or 3months (90), ending today.")
    public ApiResponse<ProgressDto> progress(@RequestParam(defaultValue = "week") String range) {
        return ApiResponse.success(memberHealthService.progress(range));
    }

    private LocalDate memberToday() {
        return memberHealthService.today();
    }
}
