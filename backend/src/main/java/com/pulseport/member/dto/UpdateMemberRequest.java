package com.pulseport.member.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.member.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Body of PUT /manage/members/{id}: basic details staff may correct. The sign-in email cannot be
 * changed here; goals, consents and Buddy settings belong to the member. A new phone another member of the
 * gym uses gives 409 PHONE_IN_USE until the request is repeated with confirmDuplicatePhone true (D68).
 */
public record UpdateMemberRequest(
        @NotBlank(message = "Full name is required") @Size(min = 2, max = 120, message = "Full name must be 2 to 120 characters") String fullName,
        @NotBlank(message = "Phone is required")
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
        Gender gender,
        @Past(message = "Date of birth must be in the past") LocalDate dateOfBirth,
        @Pattern(regexp = "^\\+?[0-9]{7,14}$", message = "Emergency contact must be 7 to 14 digits, optionally starting with +")
        String emergencyContact,
        Boolean confirmDuplicatePhone
) {}
