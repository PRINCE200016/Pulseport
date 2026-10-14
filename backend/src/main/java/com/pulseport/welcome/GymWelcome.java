package com.pulseport.welcome;

import java.time.LocalDate;

/** Everything the owner's "Welcome to PulsePort" email and onboarding kit show (W3). */
public record GymWelcome(String email, String ownerName, String gymName, String gymCode, String planName, LocalDate startDate,
                         LocalDate endDate, Integer maxBranches, Integer maxMembers, boolean aiBuddy, String branchName,
                         String branchJoinUrl, String loginUrl) {}
