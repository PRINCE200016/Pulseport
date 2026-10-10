package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.platform.dto.PlanStatusRequest;
import com.pulseport.platform.dto.SubscriptionPlanDto;
import com.pulseport.platform.dto.SubscriptionPlanRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/platform/subscription-plans")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - subscription plans", description = "Plans the platform sells to gyms")
public class PlatformSubscriptionPlanController {

    private final SubscriptionPlanService subscriptionPlanService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "List plans", description = "Paginated (size up to 100). Optional filter: active=true|false.")
    public ApiResponse<PageResponse<SubscriptionPlanDto>> list(
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(subscriptionPlanService.list(active, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Create a plan", description = "409 DUPLICATE if another plan has the same name.")
    public ApiResponse<SubscriptionPlanDto> create(@Valid @RequestBody SubscriptionPlanRequest request) {
        return ApiResponse.success(subscriptionPlanService.create(request), "Plan created");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Update a plan",
            description = "Applies to every gym on the plan. 422 PLAN_LIMIT_REACHED if maxBranches would drop below "
                    + "the active branch count of a gym currently on the plan.")
    public ApiResponse<SubscriptionPlanDto> update(@PathVariable Long id,
                                                   @Valid @RequestBody SubscriptionPlanRequest request) {
        return ApiResponse.success(subscriptionPlanService.update(id, request), "Plan updated");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Activate or deactivate a plan",
            description = "Inactive plans cannot be assigned to gyms; existing subscriptions are unaffected.")
    public ApiResponse<SubscriptionPlanDto> setStatus(@PathVariable Long id,
                                                      @Valid @RequestBody PlanStatusRequest request) {
        return ApiResponse.success(subscriptionPlanService.setActive(id, request.active()),
                request.active() ? "Plan activated" : "Plan deactivated");
    }
}
