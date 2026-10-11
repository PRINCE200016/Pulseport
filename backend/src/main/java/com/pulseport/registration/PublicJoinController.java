package com.pulseport.registration;

import com.pulseport.common.ApiResponse;
import com.pulseport.registration.dto.JoinInfoResponse;
import com.pulseport.registration.dto.MemberJoinRequest;
import com.pulseport.registration.dto.MemberJoinResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/join")
@RequiredArgsConstructor
@Tag(name = "Public registration", description = "Unauthenticated endpoints opened from QR codes and the landing page")
public class PublicJoinController {

    private final MemberJoinService memberJoinService;

    @GetMapping("/{branchQrToken}")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Gym and branch behind a branch QR",
            description = "Header of the member join page. acceptingRegistrations is false when the branch is inactive "
                    + "or the gym's service is paused. 404 for an unknown token.")
    public ApiResponse<JoinInfoResponse> info(@PathVariable String branchQrToken) {
        return ApiResponse.success(memberJoinService.info(branchQrToken));
    }

    @PostMapping("/{branchQrToken}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Register as a member of the branch",
            description = "Creates a PENDING member who waits for approval. healthDataConsent must be true "
                    + "(422 CONSENT_REQUIRED). 409 DUPLICATE for a registered email; BRANCH_INACTIVE or GYM_* when the "
                    + "branch or gym is not taking registrations. Limited to 5 per hour per IP.")
    public ApiResponse<MemberJoinResponse> join(@PathVariable String branchQrToken, @Valid @RequestBody MemberJoinRequest request) {
        return ApiResponse.success(memberJoinService.join(branchQrToken, request),
                "Registration received. You can log in once the gym approves it.");
    }
}
