package com.pulseport.fitplan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** The content of workout and diet plans (M7.7), stored as JSON on templates and member plans. */
public final class PlanContent {

    private PlanContent() {}

    /** Days rotate: day 1 on the start date, then day 2, and so on, back to day 1 after the last. */
    @Schema(name = "WorkoutContent")
    public record Workout(@NotEmpty(message = "Add at least one day") @Size(max = 14, message = "At most 14 days") List<@Valid @NotNull Day> days) {}

    @Schema(name = "WorkoutDay")
    public record Day(
            @NotBlank(message = "Name the day") @Size(max = 60, message = "At most 60 characters") String name,
            @NotEmpty(message = "Add at least one exercise") @Size(max = 20, message = "At most 20 exercises a day") List<@Valid @NotNull Exercise> exercises) {}

    @Schema(name = "WorkoutExercise")
    public record Exercise(
            @NotBlank(message = "Name the exercise") @Size(max = 80, message = "At most 80 characters") String name,
            @NotNull(message = "Sets are required") @Min(value = 1, message = "1 to 20 sets") @Max(value = 20, message = "1 to 20 sets") Integer sets,
            @NotBlank(message = "Reps are required") @Size(max = 20, message = "At most 20 characters") String reps,
            @Min(value = 0, message = "0 to 600 seconds") @Max(value = 600, message = "0 to 600 seconds") Integer restSeconds,
            @Size(max = 120, message = "At most 120 characters") String note) {}

    @Schema(name = "DietContent")
    public record Diet(@NotEmpty(message = "Add at least one meal") @Size(max = 10, message = "At most 10 meals") List<@Valid @NotNull Meal> meals) {}

    @Schema(name = "DietMeal")
    public record Meal(
            @NotBlank(message = "Name the meal") @Size(max = 40, message = "At most 40 characters") String name,
            @Pattern(regexp = "^$|^([01]\\d|2[0-3]):[0-5]\\d$", message = "Time as HH:MM") String time,
            @NotEmpty(message = "Add at least one item") @Size(max = 15, message = "At most 15 items")
            List<@NotBlank @Size(max = 80, message = "At most 80 characters") String> items,
            @Size(max = 120, message = "At most 120 characters") String note) {}
}
