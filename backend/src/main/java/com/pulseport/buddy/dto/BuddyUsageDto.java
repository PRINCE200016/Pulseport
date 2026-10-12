package com.pulseport.buddy.dto;

import com.pulseport.member.BuddyLanguage;

/**
 * GET /me/buddy/usage: what the chat screen needs to choose its state. aiEnabled is false when the
 * gym's plan has no Pulse Buddy (chat answers AI_DISABLED); consentGiven false means chat answers
 * CONSENT_REQUIRED; limit is the smaller of the plan limit and the platform limit; only successful
 * AI replies count.
 */
public record BuddyUsageDto(boolean aiEnabled, boolean consentGiven, int used, int limit, int remaining, int maxMessageChars,
                            String buddyName, BuddyLanguage buddyLanguage) {}
