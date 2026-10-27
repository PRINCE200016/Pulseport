package com.pulseport.registration.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /public/gym-registration/{token}: gym, first branch and owner account (spec 4.1). */
public record GymRegistrationRequest(
        @NotNull(message = "Gym details are required") @Valid GymDetails gym,
        @NotNull(message = "First branch details are required") @Valid BranchDetails firstBranch,
        @NotNull(message = "Owner details are required") @Valid OwnerDetails owner,
        /** Optional code of the gym that recommended PulsePort, e.g. GYM0007 (W2). */
        @Size(max = 12) @Pattern(regexp = REFERRAL_CODE, message = REFERRAL_CODE_MESSAGE) String referralCode
) {

    public static final String REFERRAL_CODE = "^$|[A-Za-z]{3}[0-9]{4,9}";
    public static final String REFERRAL_CODE_MESSAGE = "Enter a gym code like GYM0007";

    /** Without a referral code (existing callers and tests). */
    public GymRegistrationRequest(GymDetails gym, BranchDetails firstBranch, OwnerDetails owner) {
        this(gym, firstBranch, owner, null);
    }

    public static final String INDIAN_MOBILE = ValidationPatterns.INDIAN_MOBILE;
    public static final String INDIAN_MOBILE_MESSAGE = ValidationPatterns.INDIAN_MOBILE_MESSAGE;

    public record GymDetails(
            @NotBlank(message = "Gym name is required") @Size(max = 120) String name,
            @Size(max = 255) String address,
            @NotBlank(message = "City is required") @Size(max = 100) String city,
            @NotBlank(message = "State is required") @Size(max = 100) String state
    ) {}

    public record BranchDetails(
            @NotBlank(message = "Branch name is required") @Size(max = 120) String name,
            @Size(max = 255) String address,
            @NotBlank(message = "City is required") @Size(max = 100) String city,
            @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = INDIAN_MOBILE, message = INDIAN_MOBILE_MESSAGE) String phone
    ) {}

    public record OwnerDetails(
            @NotBlank(message = "Full name is required") @Size(min = 2, max = 120) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Invalid email format") @Size(max = 160) String email,
            @NotBlank(message = "Phone is required") @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = INDIAN_MOBILE, message = INDIAN_MOBILE_MESSAGE) String phone,
            @NotBlank(message = "Password is required")
            @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters") String password
    ) {}
}
