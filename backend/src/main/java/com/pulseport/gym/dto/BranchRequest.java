package com.pulseport.gym.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /owner/branches and PUT /owner/branches/{id}. */
public record BranchRequest(
        @NotBlank(message = "Branch name is required") @Size(max = 120) String name,
        @Size(max = 255) String address,
        @NotBlank(message = "City is required") @Size(max = 100) String city,
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone
) {}
