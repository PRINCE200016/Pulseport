package com.pulseport.platform.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.registration.dto.GymRegistrationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /platform/gyms: the public registration payload without the owner password. The
 * owner sets a password through an emailed single-use link.
 */
public record CreateGymRequest(
        @NotNull(message = "Gym details are required") @Valid GymRegistrationRequest.GymDetails gym,
        @NotNull(message = "First branch details are required") @Valid GymRegistrationRequest.BranchDetails firstBranch,
        @NotNull(message = "Owner details are required") @Valid OwnerContact owner,
        /** Optional code of the gym that recommended PulsePort (W2). */
        @Size(max = 12) @Pattern(regexp = GymRegistrationRequest.REFERRAL_CODE,
                message = GymRegistrationRequest.REFERRAL_CODE_MESSAGE) String referralCode
) {

    /** Without a referral code (existing callers and tests). */
    public CreateGymRequest(GymRegistrationRequest.GymDetails gym, GymRegistrationRequest.BranchDetails firstBranch,
                            OwnerContact owner) {
        this(gym, firstBranch, owner, null);
    }

    public record OwnerContact(
            @NotBlank(message = "Full name is required") @Size(min = 2, max = 120) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Invalid email format") @Size(max = 160) String email,
            @NotBlank(message = "Phone is required")
            @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone
    ) {}
}
