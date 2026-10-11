package com.pulseport.dashboard;

import com.pulseport.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/manage/dashboard")
@RequiredArgsConstructor
@Tag(name = "Manage - dashboard", description = "Figures for the Gym Owner and Branch Admin home")
public class ManageDashboardController {

    private final ManageDashboardService manageDashboardService;

    @GetMapping
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Dashboard",
            description = "Active members, pending approvals, renewals due today and this week, lapsed this month, new this month, "
                    + "members who logged today and a 14-day activity trend. Gym Owner: whole gym with per-branch rows, or one "
                    + "branchId; Branch Admin: always their own branch.")
    public ApiResponse<ManageDashboardDto> dashboard(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(manageDashboardService.dashboard(branchId));
    }
}
