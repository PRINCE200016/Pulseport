package com.pulseport.fitplan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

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

    /** todayDay: index into workout.days for today (rotating from startDate); null for diet plans or before the start. */
    @Schema(name = "MemberPlanDto")
    public record MemberPlanDto(Long id, Long gymId, Long memberId, PlanTemplate.Kind kind, String name, String description,
                                PlanContent.Workout workout, PlanContent.Diet diet, LocalDate startDate, Integer todayDay,
                                String assignedByName) {}
}
