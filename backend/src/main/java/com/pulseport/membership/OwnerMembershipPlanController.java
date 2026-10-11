package com.pulseport.membership;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.membership.dto.CreateMembershipPlanRequest;
import com.pulseport.membership.dto.MembershipPlanDto;
import com.pulseport.membership.dto.MembershipPlanStatusRequest;
import com.pulseport.membership.dto.UpdateMembershipPlanRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner/membership-plans")
@RequiredArgsConstructor
@Tag(name = "Owner - membership plans", description = "Plans the gym sells to its members")
public class OwnerMembershipPlanController {

    private final MembershipPlanService membershipPlanService;

    @GetMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "List membership plans",
            description = "Paginated (size up to 100). Filters: branchId (plans valid at that branch: its own plans and "
                    + "all-branch plans), accessType=SINGLE_BRANCH|ALL_BRANCHES, active=true|false.")
    public ApiResponse<PageResponse<MembershipPlanDto>> list(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) AccessType accessType,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(membershipPlanService.list(branchId, accessType, active, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Create a membership plan",
            description = "SINGLE_BRANCH needs branchId (an active branch of the gym); ALL_BRANCHES must not have one. "
                    + "409 DUPLICATE if a plan with the same name exists for the same branch or the whole gym.")
    public ApiResponse<MembershipPlanDto> create(@Valid @RequestBody CreateMembershipPlanRequest request) {
        return ApiResponse.success(membershipPlanService.create(request), "Membership plan created");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Update a membership plan",
            description = "Name, duration and price. Access type and branch cannot change; existing memberships keep "
                    + "their dates.")
    public ApiResponse<MembershipPlanDto> update(@PathVariable Long id, @Valid @RequestBody UpdateMembershipPlanRequest request) {
        return ApiResponse.success(membershipPlanService.update(id, request), "Membership plan updated");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Activate or deactivate a membership plan",
            description = "Inactive plans stay on existing memberships but cannot be assigned again.")
    public ApiResponse<MembershipPlanDto> setActive(@PathVariable Long id, @Valid @RequestBody MembershipPlanStatusRequest request) {
        return ApiResponse.success(membershipPlanService.setActive(id, request.active()), "Membership plan status updated");
    }
}
