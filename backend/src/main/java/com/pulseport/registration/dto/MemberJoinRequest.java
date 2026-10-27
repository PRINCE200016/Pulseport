package com.pulseport.registration.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.member.Gender;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Body of POST /public/join/{branchQrToken}. healthDataConsent must be true (D17); false gives
 * CONSENT_REQUIRED so the frontend can open the consent dialog.
 */
public record MemberJoinRequest(
        @NotBlank(message = "Full name is required") @Size(min = 2, max = 120, message = "Full name must be 2 to 120 characters") String fullName,
        @NotBlank(message = "Email is required") @Email(message = "Invalid email format") @Size(max = 160) String email,
        @NotBlank(message = "Phone is required")
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters") String password,
        Gender gender,
        @Past(message = "Date of birth must be in the past") LocalDate dateOfBirth,
        @NotNull(message = "Health data consent is required") Boolean healthDataConsent,
        /** Referral code of the member who shared the link (M7.8); unknown codes are ignored. */
        @Size(max = 12) String ref
) {}
