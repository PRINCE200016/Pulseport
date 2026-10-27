package com.pulseport.gym.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /owner/branch-admins/{id}. A different branchId moves the admin to that branch and
 * signs them out everywhere. The sign-in email cannot be changed; disable the account and create a
 * new one instead.
 */
public record UpdateBranchAdminRequest(
        @NotBlank(message = "Full name is required") @Size(min = 2, max = 120) String fullName,
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
        @NotNull(message = "Branch is required") Long branchId
) {}
