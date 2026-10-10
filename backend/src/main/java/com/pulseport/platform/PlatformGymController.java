package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.platform.dto.ApproveGymRequest;
import com.pulseport.platform.dto.GymDecisionResponse;
import com.pulseport.platform.dto.RejectGymRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/platform/gyms")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - gyms", description = "Platform Admin management of gyms")
public class PlatformGymController {

    private final PlatformGymService platformGymService;

    @PatchMapping("/{gymId}/approve")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Approve a pending gym",
            description = "Issues the gym and first-branch codes, activates the gym, branch and owner, creates the "
                    + "subscription and emails the owner. 422 INVALID_STATUS_TRANSITION if the gym is not PENDING; "
                    + "400 VALIDATION_ERROR if the plan does not exist or is inactive.")
    public ApiResponse<GymDecisionResponse> approve(@PathVariable Long gymId,
                                                    @Valid @RequestBody ApproveGymRequest request) {
        return ApiResponse.success(platformGymService.approve(gymId, request), "Gym approved");
    }

    @PatchMapping("/{gymId}/reject")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Reject a pending gym",
            description = "Sets the gym and owner to REJECTED with the reason and emails the owner. "
                    + "422 INVALID_STATUS_TRANSITION if the gym is not PENDING.")
    public ApiResponse<GymDecisionResponse> reject(@PathVariable Long gymId,
                                                   @Valid @RequestBody RejectGymRequest request) {
        return ApiResponse.success(platformGymService.reject(gymId, request), "Gym rejected");
    }
}
