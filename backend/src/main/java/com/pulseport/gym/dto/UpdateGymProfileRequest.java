package com.pulseport.gym.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of PUT /owner/gym. Replaces every editable field; gym code, status and timezone are read-only. */
public record UpdateGymProfileRequest(
        @NotBlank(message = "Gym name is required") @Size(max = 120) String name,
        @NotBlank(message = "Owner name is required") @Size(min = 2, max = 120) String ownerName,
        @NotBlank(message = "Contact email is required") @Email(message = "Invalid email format") @Size(max = 160) String email,
        @NotBlank(message = "Contact phone is required")
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
        @Size(max = 255) String address,
        @NotBlank(message = "City is required") @Size(max = 100) String city,
        @NotBlank(message = "State is required") @Size(max = 100) String state
) {}
