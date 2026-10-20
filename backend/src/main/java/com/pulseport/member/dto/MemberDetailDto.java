package com.pulseport.member.dto;

import com.pulseport.member.BuddyLanguage;
import com.pulseport.member.FitnessGoal;
import com.pulseport.member.Gender;
import com.pulseport.membership.MembershipState;
import com.pulseport.membership.dto.FreezeDtos.FreezeDto;
import com.pulseport.membership.dto.MembershipDto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** A member as seen by staff: account, profile and coverage today. */
public record MemberDetailDto(Long id, String memberCode, String fullName, String email, String phone, Long gymId,
                              Long branchId, String branchName, String status, Instant approvedAt, Instant createdAt,
                              Instant lastLoginAt, Profile profile, MembershipState membershipState, LocalDate paidUntil,
                              MembershipDto currentMembership, FreezeDto freeze) {

    /** Profile fields staff may see. Detailed health data is not part of this view (D14). */
    public record Profile(Gender gender, LocalDate dateOfBirth, BigDecimal heightCm, FitnessGoal fitnessGoal,
                          String emergencyContact, int stepGoal, int sleepGoalMinutes, int waterGoal, int currentStreak,
                          int longestStreak, boolean healthDataConsent, Instant consentAt, boolean aiBuddyEnabled,
                          BuddyLanguage buddyLanguage) {}
}
