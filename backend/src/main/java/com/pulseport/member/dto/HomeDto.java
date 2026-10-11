package com.pulseport.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.pulseport.membership.MembershipState;

import java.time.LocalDate;

/**
 * Everything the member Home screen needs in one call. streak and buddyMessage are null until
 * Phase 5; unreadNotifications is 0 until notifications arrive (Phase 4).
 */
public record HomeDto(Long memberId, String fullName, String memberCode, String gymName, String branchName, LocalDate date,
                      Today today, GoalsDto goals, boolean healthDataConsent, Membership membership,
                      int unreadNotifications, Integer streak, String buddyMessage) {

    public record Today(boolean logged, Integer steps, Integer sleepMinutes, Integer waterGlasses, int caloriesBurned,
                        int workoutMinutes) {}

    /** alert is true when the membership has expired or ends within 7 days. */
    @Schema(name = "HomeMembership")
    public record Membership(MembershipState state, LocalDate paidUntil, Long daysLeft, String planName, boolean alert) {}
}
