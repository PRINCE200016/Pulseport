package com.pulseport.health.dto;

import com.pulseport.health.BadgeCode;

import java.time.Instant;
import java.util.List;

/**
 * The member's streaks and badges (spec 9.8 GET /me/badges). earned is oldest first; locked lists
 * the remaining badges in display order with how to earn them.
 */
public record BadgesDto(int currentStreak, int longestStreak, List<EarnedBadge> earned, List<LockedBadge> locked) {

    public record EarnedBadge(BadgeCode code, String title, String howToEarn, Instant earnedAt) {}

    public record LockedBadge(BadgeCode code, String title, String howToEarn) {}
}
