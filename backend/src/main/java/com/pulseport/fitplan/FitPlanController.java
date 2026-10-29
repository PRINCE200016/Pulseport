package com.pulseport.fitplan;

import com.pulseport.common.ApiResponse;
import com.pulseport.fitplan.PlanDtos.AssignRequest;
import com.pulseport.fitplan.PlanDtos.MemberPlanDto;
import com.pulseport.fitplan.PlanDtos.TemplateDto;
import com.pulseport.fitplan.PlanDtos.TemplateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Workout and diet plans", description = "Plan templates, assignment to members and the member's plan (M7.7, feature WORKOUT_PLANS)")
public class FitPlanController {

    private static final String GATE = " Needs WORKOUT_PLANS on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";
    private static final String STAFF = "hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')";

    private final FitPlanService service;

    @GetMapping("/manage/plan-templates")
    @PreAuthorize(STAFF)
    @Operation(summary = "List plan templates", description = "kind WORKOUT or DIET, or both." + GATE)
    public ApiResponse<List<TemplateDto>> templates(@RequestParam(required = false) PlanTemplate.Kind kind) {
        return ApiResponse.success(service.templates(kind));
    }

    @PostMapping("/manage/plan-templates")
    @PreAuthorize(STAFF)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a plan template",
            description = "Workout: 1-14 days of 1-20 exercises (sets 1-20, reps text, rest 0-600 s). Diet: 1-10 meals of 1-15 items." + GATE)
    public ApiResponse<TemplateDto> create(@Valid @RequestBody TemplateRequest request) {
        return ApiResponse.success(service.create(request), "Plan added");
    }

    @PutMapping("/manage/plan-templates/{id}")
    @PreAuthorize(STAFF)
    @Operation(summary = "Edit a plan template", description = "Members keep the copy they were given." + GATE)
    public ApiResponse<TemplateDto> update(@PathVariable Long id, @Valid @RequestBody TemplateRequest request) {
        return ApiResponse.success(service.update(id, request), "Plan updated");
    }

    @GetMapping("/manage/members/{memberId}/plans")
    @PreAuthorize(STAFF)
    @Operation(summary = "A member's active plans", description = "At most one workout and one diet plan." + GATE)
    public ApiResponse<List<MemberPlanDto>> memberPlans(@PathVariable Long memberId) {
        return ApiResponse.success(service.memberPlans(memberId));
    }

    @PostMapping("/manage/members/{memberId}/plans")
    @PreAuthorize(STAFF)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Assign a plan", description = "Copies the template; replaces the member's active plan of the same kind." + GATE)
    public ApiResponse<MemberPlanDto> assign(@PathVariable Long memberId, @Valid @RequestBody AssignRequest request) {
        return ApiResponse.success(service.assign(memberId, request), "Plan assigned");
    }

    @DeleteMapping("/manage/members/{memberId}/plans/{kind}")
    @PreAuthorize(STAFF)
    @Operation(summary = "End a member's plan", description = "Ends the active WORKOUT or DIET plan." + GATE)
    public ApiResponse<Void> end(@PathVariable Long memberId, @PathVariable PlanTemplate.Kind kind) {
        service.end(memberId, kind);
        return ApiResponse.success(null, "Plan ended");
    }

    @GetMapping("/me/plans")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My workout and diet plans", description = "Active plans with today's workout day; empty without the feature.")
    public ApiResponse<List<MemberPlanDto>> mine() {
        return ApiResponse.success(service.mine());
    }

    @PutMapping("/me/plans/workout/done")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Tick today's workout as done", description = "D78: one a day; again changes nothing. 422 "
            + "INVALID_STATUS_TRANSITION without a workout plan or before it starts; 403 FEATURE_NOT_IN_PLAN without WORKOUT_PLANS.")
    public ApiResponse<PlanDtos.WorkoutDoneDto> markDone() {
        return ApiResponse.success(service.markDone(), "Workout done");
    }

    @DeleteMapping("/me/plans/workout/done")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Undo today's workout tick", description = "D78: only today's tick can be undone.")
    public ApiResponse<Void> undoDone() {
        service.undoDone();
        return ApiResponse.success(null, "Workout tick removed");
    }

    @GetMapping("/me/plans/workout/completion")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My workout plan completion", description = "D89: the same numbers staff see (D78): ticked days out of "
            + "plan days in the last 7 and 30 days, and the ticked dates, newest first. Without WORKOUT_PLANS: hasPlan false and zeros.")
    public ApiResponse<PlanDtos.CompletionDto> myCompletion() {
        return ApiResponse.success(service.myCompletion());
    }

    @GetMapping("/manage/members/{memberId}/plans/workout/completion")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Workout plan completion", description = "D78: ticked days out of plan days in the last 7 and 30 days, and the ticked dates.")
    public ApiResponse<PlanDtos.CompletionDto> completion(@PathVariable Long memberId) {
        return ApiResponse.success(service.completion(memberId));
    }
}
