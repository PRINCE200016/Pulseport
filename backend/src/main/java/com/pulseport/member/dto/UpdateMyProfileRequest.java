package com.pulseport.member.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.member.FitnessGoal;
import com.pulseport.member.Gender;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Body of PUT /me/profile. The sign-in email cannot change here. */
public record UpdateMyProfileRequest(
        @NotBlank(message = "Full name is required") @Size(min = 2, max = 120, message = "Full name must be 2 to 120 characters") String fullName,
        @NotBlank(message = "Phone is required")
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
        Gender gender,
        @Past(message = "Date of birth must be in the past") LocalDate dateOfBirth,
        @DecimalMin(value = "50.0", message = "Height must be at least 50 cm") @DecimalMax(value = "260.0", message = "Height must be at most 260 cm")
        @Digits(integer = 3, fraction = 1, message = "Height has one decimal place") BigDecimal heightCm,
        FitnessGoal fitnessGoal,
        @Pattern(regexp = "^\\+?[0-9]{7,14}$", message = "Emergency contact must be 7 to 14 digits, optionally starting with +")
        String emergencyContact
) {}
