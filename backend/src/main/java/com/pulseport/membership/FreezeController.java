package com.pulseport.membership;

import com.pulseport.common.ApiResponse;
import com.pulseport.membership.dto.FreezeDtos.FreezeDto;
import com.pulseport.membership.dto.FreezeDtos.FreezeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/manage/members/{memberId}")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
@Tag(name = "Membership freeze", description = "Pause a member's membership for travel or injury (M7.4, feature FREEZE)")
public class FreezeController {

    private static final String GATE = " Needs FREEZE on the gym's plan (else 403 FEATURE_NOT_IN_PLAN). 404 outside the caller's scope.";

    private final FreezeService freezeService;

    @PostMapping("/freeze")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Freeze the membership",
            description = "7-90 days from startDate (today by default, at most 30 days ahead), reason required. The covering "
                    + "membership and later ones move by the frozen days. At most 2 freezes and 90 frozen days per membership "
                    + "(422 INVALID_STATUS_TRANSITION / 400); 409 DUPLICATE when it overlaps another freeze." + GATE)
    public ApiResponse<FreezeDto> freeze(@PathVariable Long memberId, @Valid @RequestBody FreezeRequest request) {
        return ApiResponse.success(freezeService.freeze(memberId, request), "Membership frozen");
    }

    @PostMapping("/unfreeze")
    @Operation(summary = "End the freeze now",
            description = "Ends the running freeze today (or cancels a planned one); the unused days come off the membership. "
                    + "422 INVALID_STATUS_TRANSITION without a running or planned freeze." + GATE)
    public ApiResponse<FreezeDto> unfreeze(@PathVariable Long memberId) {
        return ApiResponse.success(freezeService.unfreeze(memberId), "Freeze ended");
    }

    @GetMapping("/freezes")
    @Operation(summary = "Freeze history", description = "Newest first." + GATE)
    public ApiResponse<List<FreezeDto>> history(@PathVariable Long memberId) {
        return ApiResponse.success(freezeService.history(memberId));
    }
}
