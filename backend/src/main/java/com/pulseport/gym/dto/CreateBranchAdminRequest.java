package com.pulseport.gym.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /owner/branch-admins. The password is generated and emailed, never chosen here. */
public record CreateBranchAdminRequest(
        @NotBlank(message = "Full name is required") @Size(min = 2, max = 120) String fullName,
        @NotBlank(message = "Email is required") @Email(message = "Invalid email format") @Size(max = 160) String email,
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
        @NotNull(message = "Branch is required") Long branchId
) {}
