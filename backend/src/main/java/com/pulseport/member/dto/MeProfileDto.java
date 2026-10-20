package com.pulseport.member.dto;

import com.pulseport.member.BuddyLanguage;
import com.pulseport.member.FitnessGoal;
import com.pulseport.member.Gender;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * The member's own account, profile, goals, consents and Buddy settings. branchLocation is where the
 * member's branch is, for the Directions link (D52); null without a branch.
 */
public record MeProfileDto(Long id, String memberCode, String fullName, String email, String phone, String uiLanguage,
                           Long gymId, String gymName, Long branchId, String branchName,
                           Gender gender, LocalDate dateOfBirth, BigDecimal heightCm, FitnessGoal fitnessGoal,
                           String emergencyContact, GoalsDto goals, int currentStreak, int longestStreak,
                           boolean healthDataConsent, Instant consentAt, boolean aiBuddyEnabled, Instant aiConsentAt,
                           String buddyName, BuddyLanguage buddyLanguage, BranchLocation branchLocation) {

    /** address is "address, city"; latitude/longitude and mapUrl are null until the owner sets them. */
    public record BranchLocation(String address, BigDecimal latitude, BigDecimal longitude, String mapUrl) {}
}
