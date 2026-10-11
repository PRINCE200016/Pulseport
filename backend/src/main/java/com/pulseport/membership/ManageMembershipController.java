package com.pulseport.membership;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.membership.dto.CancelMembershipRequest;
import com.pulseport.membership.dto.MembershipDto;
import com.pulseport.membership.dto.RenewalDueDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/manage")
@RequiredArgsConstructor
@Tag(name = "Manage - memberships", description = "Cancelling memberships and memberships ending soon")
public class ManageMembershipController {

    private final MembershipService membershipService;

    @PatchMapping("/memberships/{id}/cancel")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Cancel a membership", description = "Only ACTIVE memberships; the reason is required and kept.")
    public ApiResponse<MembershipDto> cancel(@PathVariable Long id, @Valid @RequestBody CancelMembershipRequest request) {
        return ApiResponse.success(membershipService.cancel(id, request.reason()), "Membership cancelled");
    }

    @GetMapping("/renewals-due")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Memberships ending soon",
            description = "ACTIVE members whose paid-up coverage ends within days (1 to 90, default 7) and who have not "
                    + "renewed, soonest first. Gym Owner: optional branchId; Branch Admin: own branch.")
    public ApiResponse<PageResponse<RenewalDueDto>> renewalsDue(
            @RequestParam(defaultValue = "7") int days,
            @RequestParam(required = false) Long branchId,
            @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(membershipService.renewalsDue(days, branchId, pageable));
    }
}
