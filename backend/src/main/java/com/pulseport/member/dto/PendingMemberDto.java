package com.pulseport.member.dto;

import com.pulseport.member.Gender;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A member registration waiting for approval (oldest first in the list). phoneMatch: other members of the
 * gym with the same phone, so staff can spot a second account (D68); null when there are none.
 */
public record PendingMemberDto(Long id, String fullName, String email, String phone, Long branchId, String branchName,
                               Gender gender, LocalDate dateOfBirth, Instant registeredAt, PhoneMatchDto phoneMatch) {}
