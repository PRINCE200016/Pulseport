package com.pulseport.member.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.member.Gender;
import com.pulseport.membership.dto.AssignMembershipRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Body of POST /manage/members: a member added by staff. branchId is required for a Gym Owner and
 * ignored for a Branch Admin unless it names another branch (404). membership (at least planId) is
 * required (D65: staff always start a member on a plan) and follows the assign rules (POST
 * /manage/members/{id}/memberships); the bulk import is not affected. A phone another member of the gym
 * uses gives 409 PHONE_IN_USE until the request is repeated with confirmDuplicatePhone true (D68).
 */
public record CreateMemberRequest(
        @NotBlank(message = "Full name is required") @Size(min = 2, max = 120, message = "Full name must be 2 to 120 characters") String fullName,
        @NotBlank(message = "Phone is required")
        @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
        @NotBlank(message = "Email is required") @Email(message = "Invalid email format") @Size(max = 160) String email,
        Gender gender,
        @Past(message = "Date of birth must be in the past") LocalDate dateOfBirth,
        Long branchId,
        @NotNull(message = "Choose a membership plan") @Valid AssignMembershipRequest membership,
        Boolean confirmDuplicatePhone
) {}
