package com.pulseport.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.pulseport.membership.MembershipState;

import java.time.LocalDate;

/**
 * Everything the member Home screen needs in one call. streak is the current streak in days (0 when
 * none; M5.1). buddyMessage is today's Buddy template message in the buddy language (comeback, goal
 * hit, streak or morning; M5.2, no AI call), shown as the once-a-day greeting and then as the
 * BuddyCard; buddyName is the member's name for the buddy (Pulsy by default, D36).
 */
public record HomeDto(Long memberId, String fullName, String memberCode, String gymName, String branchName, LocalDate date,
                      Today today, GoalsDto goals, boolean healthDataConsent, Membership membership,
                      int unreadNotifications, Integer streak, String buddyName, String buddyMessage) {

    public record Today(boolean logged, Integer steps, Integer sleepMinutes, Integer waterGlasses, int caloriesBurned,
                        int workoutMinutes) {}

    /** alert is true when the membership has expired or ends within 7 days. */
    @Schema(name = "HomeMembership")
    public record Membership(MembershipState state, LocalDate paidUntil, Long daysLeft, String planName, boolean alert) {}
}
