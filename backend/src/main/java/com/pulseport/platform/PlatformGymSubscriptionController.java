package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.platform.dto.GymSubscriptionDto;
import com.pulseport.platform.dto.RecordSubscriptionRequest;
import com.pulseport.platform.dto.RecordSubscriptionResponse;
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
@RequestMapping("/api/v1/platform/gyms/{gymId}/subscriptions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - gym subscriptions", description = "Subscription history and offline renewals")
public class PlatformGymSubscriptionController {

    private final GymSubscriptionService gymSubscriptionService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Subscription history of a gym", description = "Newest period first by default; paginated.")
    public ApiResponse<PageResponse<GymSubscriptionDto>> history(
            @PathVariable Long gymId,
            @PageableDefault(size = 20, sort = {"startDate", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(gymSubscriptionService.history(gymId, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Record a renewal or plan change paid offline",
            description = "startDate defaults to the day after the current coverage (early renewal) or today if the "
                    + "grace period has passed. Returns the gym to ACTIVE from GRACE, ON_HOLD or BLOCKED. "
                    + "422 PLAN_LIMIT_REACHED if the plan allows fewer branches than the gym has active; "
                    + "422 INVALID_STATUS_TRANSITION for PENDING, REJECTED or deletion-stage gyms.")
    public ApiResponse<RecordSubscriptionResponse> record(@PathVariable Long gymId,
                                                          @Valid @RequestBody RecordSubscriptionRequest request) {
        return ApiResponse.success(gymSubscriptionService.record(gymId, request), "Subscription recorded");
    }
}
