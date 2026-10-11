package com.pulseport.member;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.member.dto.InactiveMemberDto;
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
@RequestMapping("/api/v1/manage")
@RequiredArgsConstructor
@Tag(name = "Manage - members", description = "Members and their memberships (Gym Owner: all branches; Branch Admin: own branch)")
public class ManageInactiveMemberController {

    private final InactiveMemberService inactiveMemberService;

    @GetMapping("/inactive-members")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Inactive members",
            description = "ACTIVE members with no daily log and no attendance check-in for the last `days` full days and today "
                    + "(1 to 90, default 7), who joined before that. lastActiveDate falls back to the approval date. Gym Owner: "
                    + "optional branchId; Branch Admin: own branch. Sort: fullName, userCode, approvedAt, id.")
    public ApiResponse<PageResponse<InactiveMemberDto>> list(
            @RequestParam(defaultValue = "7") int days,
            @RequestParam(required = false) Long branchId,
            @PageableDefault(size = 20, sort = "fullName", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(inactiveMemberService.list(days, branchId, pageable));
    }
}
