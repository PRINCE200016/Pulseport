package com.pulseport.datarights;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.datarights.dto.DeletionRequestDto;
import com.pulseport.datarights.dto.RejectDeletionRequest;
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
@RequestMapping("/api/v1/manage/delete-requests")
@RequiredArgsConstructor
@Tag(name = "Manage - deletion requests",
        description = "Members' account deletion requests (Gym Owner: all branches; Branch Admin: members of own branch)")
public class ManageDeletionRequestController {

    private final AccountDeletionService accountDeletionService;

    @GetMapping
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Account deletion requests",
            description = "Newest first; status PENDING, DONE or REJECTED (default all). Scope follows the member's current "
                    + "branch (D5). Gym Owner: every branch, optionally one branchId. Branch Admin: own branch, whatever "
                    + "branchId is passed. Processed requests show the anonymised account (name 'Deleted member').")
    public ApiResponse<PageResponse<DeletionRequestDto>> list(
            @RequestParam(required = false) DeletionRequestStatus status,
            @RequestParam(required = false) Long branchId,
            @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(accountDeletionService.list(status, branchId, pageable));
    }

    @PatchMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Approve: anonymise the member",
            description = "Deletes the member's logs, workouts, weights, badges, visits, Buddy chats, recaps, usage, "
                    + "notifications, sessions and password links; resets the profile; replaces name, email and phone; "
                    + "the account becomes INACTIVE and cannot sign in or be reactivated. Memberships (payment records) "
                    + "and transfer history stay with the anonymised account. Emails the member's old address. Cannot be "
                    + "undone. 422 INVALID_STATUS_TRANSITION if already processed. Audited.")
    public ApiResponse<AccountDeletionService.ProcessedRequest> approve(@PathVariable Long id) {
        return ApiResponse.success(accountDeletionService.approve(id), "Member account deleted");
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Reject a deletion request",
            description = "The member is told the reason (in-app and email). 422 INVALID_STATUS_TRANSITION if already "
                    + "processed. Audited.")
    public ApiResponse<AccountDeletionService.ProcessedRequest> reject(@PathVariable Long id,
                                                                      @Valid @RequestBody RejectDeletionRequest request) {
        return ApiResponse.success(accountDeletionService.reject(id, request.reason()), "Deletion request rejected");
    }
}
