package com.pulseport.member;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.member.dto.ApproveMemberRequest;
import com.pulseport.member.dto.MemberDecisionDto;
import com.pulseport.member.dto.PendingMemberDto;
import com.pulseport.member.dto.RejectMemberRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
@RequestMapping("/api/v1/manage/approvals")
@RequiredArgsConstructor
@Tag(name = "Manage - approvals", description = "Pending member registrations (Gym Owner: all branches; Branch Admin: own branch)")
public class ManageApprovalController {

    private final MemberApprovalService memberApprovalService;

    @GetMapping
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Pending member registrations",
            description = "Oldest first by default. Gym Owner: every branch, optionally one branchId. Branch Admin: own "
                    + "branch only, whatever branchId is passed. Sort fields: createdAt, fullName, branchId, id.")
    public ApiResponse<PageResponse<PendingMemberDto>> pending(
            @RequestParam(required = false) Long branchId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(memberApprovalService.pending(branchId, pageable));
    }

    @PatchMapping("/{memberId}/approve")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Approve a member",
            description = "Issues the member code, activates the account and creates the first membership. The plan must be "
                    + "active and valid at the member's branch. 422 PLAN_LIMIT_REACHED at the gym's max_members.")
    public ApiResponse<MemberDecisionDto> approve(@PathVariable Long memberId, @Valid @RequestBody ApproveMemberRequest request) {
        return ApiResponse.success(memberApprovalService.approve(memberId, request), "Member approved");
    }

    @PatchMapping("/{memberId}/reject")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Reject a member registration", description = "The member sees the reason when trying to log in.")
    public ApiResponse<MemberDecisionDto> reject(@PathVariable Long memberId, @Valid @RequestBody RejectMemberRequest request) {
        return ApiResponse.success(memberApprovalService.reject(memberId, request.reason()), "Registration rejected");
    }
}
