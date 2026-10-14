package com.pulseport.welcome;

import com.pulseport.branding.OpeningDay;

import java.time.LocalDate;
import java.util.List;

/** Everything the member welcome email and PDF kit show (W3); assembled after the approval commits. */
public record MemberWelcome(String email, String fullName, String memberCode, String gymName, String gymCode, String logoUrl,
                            String branchName, String branchAddress, String branchPhone, String whatsapp, String welcomeMessage,
                            List<String> facilities, List<OpeningDay> openingHours, String planName, LocalDate startDate,
                            LocalDate endDate, String loginUrl) {}
