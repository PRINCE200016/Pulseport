package com.pulseport.buddy.dto;

import java.time.LocalDate;

/**
 * GET /me/buddy/usage: today's AI messages in the gym timezone. planEnabled is the gym plan's
 * ai_buddy_enabled; consentGiven is the member's AI consent; chat works only when both are true.
 */
public record BuddyUsageDto(LocalDate date, int used, int limit, int remaining, boolean planEnabled, boolean consentGiven) {}
