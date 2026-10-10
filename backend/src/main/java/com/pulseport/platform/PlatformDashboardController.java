package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.platform.dto.PlatformDashboardDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - dashboard", description = "Platform-wide figures")
public class PlatformDashboardController {

    private final PlatformDashboardService platformDashboardService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Platform dashboard",
            description = "Gym counts by status, pending requests, offline revenue recorded this month and year, "
                    + "and gyms with renewals due within 15 days.")
    public ApiResponse<PlatformDashboardDto> dashboard() {
        return ApiResponse.success(platformDashboardService.dashboard());
    }
}
