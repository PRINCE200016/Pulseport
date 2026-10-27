package com.pulseport.fitplan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Workout and diet plan requests and responses (M7.7). */
public final class PlanDtos {

    private PlanDtos() {}

    /** A WORKOUT template needs workout content, a DIET template diet content. */
    @Schema(name = "PlanTemplateRequest")
    public record TemplateRequest(
            @NotNull(message = "Kind is required") PlanTemplate.Kind kind,
            @NotBlank(message = "Name is required") @Size(max = 80, message = "Name can be at most 80 characters") String name,
            @Size(max = 300, message = "Description can be at most 300 characters") String description,
            @Valid PlanContent.Workout workout,
            @Valid PlanContent.Diet diet,
            Boolean active
    ) {}

    @Schema(name = "PlanTemplateDto")
    public record TemplateDto(Long id, PlanTemplate.Kind kind, String name, String description, PlanContent.Workout workout,
                              PlanContent.Diet diet, boolean active) {}

    @Schema(name = "AssignPlanRequest")
    public record AssignRequest(@NotNull(message = "Choose a plan") Long templateId, LocalDate startDate) {}

    /**
     * todayDay: index into workout.days for today (rotating from startDate); null for diet plans or before the start.
     * doneToday (D78): the member ticked today's workout; null for diet plans.
     */
    @Schema(name = "MemberPlanDto")
    public record MemberPlanDto(Long id, Long gymId, Long memberId, PlanTemplate.Kind kind, String name, String description,
                                PlanContent.Workout workout, PlanContent.Diet diet, LocalDate startDate, Integer todayDay,
                                String assignedByName, Boolean doneToday) {}

    /** Today's workout ticked as done (D78). */
    @Schema(name = "WorkoutDoneDto")
    public record WorkoutDoneDto(LocalDate date, int dayIndex) {}

    /**
     * Workout plan completion (D78): days ticked as done out of the plan days in the last 7 and 30 days
     * (counted from the plan start, today included), and the ticked dates of the last 30 days, newest first.
     */
    @Schema(name = "WorkoutCompletionDto")
    public record CompletionDto(boolean hasPlan, int done7, int planned7, int done30, int planned30, List<LocalDate> doneDates) {}
}
