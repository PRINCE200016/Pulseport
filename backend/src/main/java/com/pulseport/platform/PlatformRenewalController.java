package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.platform.dto.RenewalDueDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/renewals-due")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - renewals", description = "Gyms whose subscription ends soon")
public class PlatformRenewalController {

    private final GymSubscriptionService gymSubscriptionService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Gyms whose latest subscription ends within the given number of days",
            description = "days: 1 to 90, default 15. Sorted by end date (soonest first); includes gyms already in "
                    + "grace (negative daysLeft) and on hold. Gyms that have renewed are not listed. Paginated.")
    public ApiResponse<PageResponse<RenewalDueDto>> renewalsDue(@RequestParam(defaultValue = "15") int days,
                                                                Pageable pageable) {
        return ApiResponse.success(gymSubscriptionService.renewalsDue(days, pageable));
    }
}
