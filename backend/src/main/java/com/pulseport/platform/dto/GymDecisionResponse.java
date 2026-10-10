package com.pulseport.platform.dto;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscription;
import com.pulseport.gym.SubscriptionStatus;

import java.time.Instant;
import java.time.LocalDate;

/** Result of approving or rejecting a gym. Approval fields are null for a rejection. */
public record GymDecisionResponse(
        Long id,
        String gymCode,
        String name,
        GymStatus status,
        Instant approvedAt,
        String rejectionReason,
        String firstBranchCode,
        SubscriptionSummary subscription
) {

    public record SubscriptionSummary(
            Long id,
            Long planId,
            String planName,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate graceEndDate,
            SubscriptionStatus status
    ) {
        public static SubscriptionSummary of(GymSubscription subscription, String planName) {
            return new SubscriptionSummary(subscription.getId(), subscription.getPlanId(), planName,
                    subscription.getStartDate(), subscription.getEndDate(), subscription.getGraceEndDate(),
                    subscription.getStatus());
        }
    }

    public static GymDecisionResponse approved(Gym gym, String firstBranchCode, SubscriptionSummary subscription) {
        return new GymDecisionResponse(gym.getId(), gym.getGymCode(), gym.getName(), gym.getStatus(),
                gym.getApprovedAt(), null, firstBranchCode, subscription);
    }

    public static GymDecisionResponse rejected(Gym gym) {
        return new GymDecisionResponse(gym.getId(), null, gym.getName(), gym.getStatus(),
                null, gym.getRejectionReason(), null, null);
    }
}
