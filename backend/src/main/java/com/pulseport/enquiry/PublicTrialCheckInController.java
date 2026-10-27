package com.pulseport.enquiry;

import com.pulseport.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/check-in")
@RequiredArgsConstructor
@Tag(name = "Public - trial check-in", description = "Trial pass holders check in by the branch QR (D76)")
public class PublicTrialCheckInController {

    private final TrialCheckInService trialCheckInService;

    @Schema(name = "TrialCheckInRequest")
    public record Request(@NotBlank(message = "Enter your trial code") @Size(max = 12) String trialCode,
                          @NotBlank(message = "Enter your phone number") @Size(max = 20) String phone) {}

    @PostMapping("/{checkinToken}/trial")
    @Operation(summary = "Check in with a trial pass",
            description = "D76. No sign-in: the branch check-in QR token, the trial code and the guest phone (any written form). "
                    + "alreadyCheckedIn true for a repeat scan the same day. 404 for an unknown code or wrong phone; 403 for "
                    + "another branch or a branch not recording visits; 422 INVALID_STATUS_TRANSITION before or after the trial "
                    + "days. 429 after 30 tries an hour per IP.")
    public ApiResponse<TrialCheckInService.Result> checkIn(@PathVariable String checkinToken, @Valid @RequestBody Request request) {
        TrialCheckInService.Result result = trialCheckInService.checkIn(checkinToken, request.trialCode(), request.phone());
        return ApiResponse.success(result, result.alreadyCheckedIn() ? "Already checked in today" : "Checked in");
    }
}
