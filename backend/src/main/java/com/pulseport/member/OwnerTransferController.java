package com.pulseport.member;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.member.dto.MemberTransferDto;
import com.pulseport.member.dto.MemberTransferResultDto;
import com.pulseport.member.dto.TransferMemberRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner")
@RequiredArgsConstructor
@Tag(name = "Owner - transfers", description = "Member transfers between branches of the Gym Owner's gym")
public class OwnerTransferController {

    private final MemberTransferService memberTransferService;

    @PostMapping("/members/{id}/transfer")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Transfer a member to another branch",
            description = "Moves the member to an active branch of the same gym (400 VALIDATION_ERROR on toBranchId if the branch "
                    + "is inactive or is the current branch; 404 for another gym's member or branch). History moves with the member; "
                    + "the member is signed out (TOKEN_INVALID on the next request). newPlanRequired=true when the member's "
                    + "SINGLE_BRANCH plan does not cover the new branch.")
    public ApiResponse<MemberTransferResultDto> transfer(@PathVariable Long id, @Valid @RequestBody TransferMemberRequest request) {
        return ApiResponse.success(memberTransferService.transfer(id, request), "Member transferred");
    }

    @GetMapping("/transfers")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Transfer history",
            description = "Paginated (size up to 100), newest first. Optional filters: memberId, branchId (from or to). "
                    + "Sort: id, transferredAt.")
    public ApiResponse<PageResponse<MemberTransferDto>> list(
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) Long branchId,
            @PageableDefault(size = 20, sort = {"transferredAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(memberTransferService.list(memberId, branchId, pageable));
    }
}
