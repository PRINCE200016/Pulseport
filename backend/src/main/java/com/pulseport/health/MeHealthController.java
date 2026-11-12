package com.pulseport.health;

import com.pulseport.common.ApiResponse;
import com.pulseport.health.dto.DailyLogRequest;
import com.pulseport.health.dto.DayLogDto;
import com.pulseport.health.dto.ProgressDto;
import com.pulseport.health.dto.WeightDto;
import com.pulseport.health.dto.WeightRequest;
import com.pulseport.health.dto.WorkoutDto;
import com.pulseport.health.dto.WorkoutInsightDtos.BalanceDto;
import com.pulseport.health.dto.WorkoutInsightDtos.ExerciseDto;
import com.pulseport.health.dto.WorkoutInsightDtos.SuggestDto;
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
    private final WorkoutInsightService workoutInsightService;

    @GetMapping("/logs/daily")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My day", description = "Steps, sleep, water, mood (D88), workouts and estimated calories of a date (today by default).")
    public ApiResponse<DayLogDto> day(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(memberHealthService.day(date != null ? date : memberToday()));
    }

    @PutMapping("/logs/daily/{date}")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Save my day",
            description = "Upsert of steps, sleep, water and mood (1-5, D88); null or omitted clears a value. Only the last 7 days (D18); needs health-data "
                    + "consent (422 CONSENT_REQUIRED). Recalculates the day's calories.")
    public ApiResponse<DayLogDto> saveDay(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                          @Valid @RequestBody DailyLogRequest request) {
        return ApiResponse.success(memberHealthService.saveDay(date, request), "Saved");
    }

    @PostMapping("/workouts")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Add a workout",
            description = "Calories are calculated from the MET value and the weight on that day. D91 quick log: a date in the "
                    + "last 7 days; workoutTypeId may be left out (cardio-only sessions count as cardio machines, flexibility-only "
                    + "as yoga, others as general weight training); optional bodyParts, effort 1-5 and catalogue exercises with "
                    + "optional sets, reps and weight (the stored parts add each exercise's main part); planDone=true also ticks "
                    + "that day's plan workout when there is one. Several sessions a day are fine.")
    public ApiResponse<WorkoutDto> addWorkout(@Valid @RequestBody WorkoutRequest request) {
        return ApiResponse.success(memberHealthService.addWorkout(request), "Workout added");
    }

    @GetMapping("/exercises")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Exercises to choose from", description = "The active exercise catalogue (D91) with English and Hindi names, by "
            + "name; bodyPart narrows to exercises training that part (main or second part).")
    public ApiResponse<List<ExerciseDto>> exercises(@RequestParam(required = false) BodyPart bodyPart) {
        return ApiResponse.success(workoutInsightService.exercises(bodyPart));
    }

    @GetMapping("/workouts/suggest")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Prefill for the quick log",
            description = "For date (default today, not in the future): the session already logged that day, the minutes of that "
                    + "day's visit (punch-in to punch-out, rounded to 5), body parts from the plan day or else the same weekday a "
                    + "week before, the plan day's exercises matched to the catalogue and their last logged sets, reps and weight "
                    + "(D91).")
    public ApiResponse<SuggestDto> suggest(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(workoutInsightService.suggest(date));
    }

    @GetMapping("/workouts/balance")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Body-part balance",
            description = "Sessions and minutes per body part over the last 7 or 30 days (default 30), the parts missed and one to "
                    + "focus on (D92). Synced phone workouts have no parts and are left out. Below 3 sessions with parts, missed "
                    + "and focus are null (minSessionsMet false).")
    public ApiResponse<BalanceDto> balance(@RequestParam(required = false) Integer days) {
        return ApiResponse.success(workoutInsightService.myBalance(days));
    }

    @PutMapping("/workouts/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Change a workout", description = "Duration, and optionally type, body parts, effort and exercises (D91: left "
            + "out keeps them, an empty list clears them); the date stays. 404 for another member's workout.")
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
