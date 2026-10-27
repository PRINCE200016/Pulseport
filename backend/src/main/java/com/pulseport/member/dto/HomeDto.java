package com.pulseport.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.pulseport.membership.MembershipState;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Everything the member Home screen needs in one call. streak is the current streak in days (0 when
 * none; M5.1); buddyMessage is Pulsy's template message for Home (M5.2, D36); contact is for the
 * renewal nudge (D71).
 */
public record HomeDto(Long memberId, String fullName, String memberCode, String gymName, String branchName, LocalDate date,
                      Today today, GoalsDto goals, boolean healthDataConsent, Membership membership,
                      int unreadNotifications, Integer streak, String buddyMessage, Contact contact) {

    public record Today(boolean logged, Integer steps, Integer sleepMinutes, Integer waterGlasses, int caloriesBurned,
                        int workoutMinutes) {}

    /**
     * alert is true when the membership has expired or ends within 7 days. renewPlanName and renewPrice
     * (D71): the plan a renewal on the same plan would use (that of the latest membership) at its current
     * price; both null when there is none or the gym no longer offers it.
     */
    @Schema(name = "HomeMembership")
    public record Membership(MembershipState state, LocalDate paidUntil, Long daysLeft, String planName, boolean alert,
                             String renewPlanName, BigDecimal renewPrice) {}

    /** How to reach the gym about a renewal (D71): the branch phone (else the gym phone) and the gym page WhatsApp; null when not set. */
    @Schema(name = "HomeContact")
    public record Contact(String phone, String whatsapp) {}
}
