package com.pulseport.membership;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.membership.dto.MembershipPlanDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/manage/membership-plans")
@RequiredArgsConstructor
@Tag(name = "Manage - membership plans", description = "Read-only plan list for assigning memberships")
public class ManageMembershipPlanController {

    private final MembershipPlanService membershipPlanService;

    @GetMapping
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Membership plans (read-only)",
            description = "Gym Owner: every plan of the gym (optionally only those valid at branchId). Branch Admin: the "
                    + "plans of their own branch and the all-branch plans, whatever branchId is passed. Optional active filter.")
    public ApiResponse<PageResponse<MembershipPlanDto>> list(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 50, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(membershipPlanService.list(branchId, null, active, pageable));
    }
}
