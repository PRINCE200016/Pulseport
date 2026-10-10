package com.pulseport.gym;

import com.pulseport.common.ApiResponse;
import com.pulseport.gym.dto.OwnerSubscriptionDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner/subscription")
@RequiredArgsConstructor
@Tag(name = "Owner - subscription", description = "The Gym Owner's PulsePort subscription")
public class OwnerSubscriptionController {

    private final OwnerSubscriptionService ownerSubscriptionService;

    @GetMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "My subscription",
            description = "Current plan and period, any early renewal, paid-until date, and branches and members used "
                    + "against the plan limits. Always for the caller's own gym.")
    public ApiResponse<OwnerSubscriptionDto> mySubscription() {
        return ApiResponse.success(ownerSubscriptionService.mySubscription());
    }
}
