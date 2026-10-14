package com.pulseport.platform.dto;

import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.GymStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Platform Admin view of one gym: profile, owner, branches, usage against plan limits, coverage. */
public record GymDetailDto(
        Long id,
        String gymCode,
        String name,
        String ownerName,
        String email,
        String phone,
        String address,
        String city,
        String state,
        String timezone,
        GymStatus status,
        String rejectionReason,
        Instant createdAt,
        Instant approvedAt,
        Instant blockedAt,
        Instant deletionScheduledAt,
        /** When the daily job deletes the data of a DELETION_SCHEDULED gym; otherwise null (M6.2). */
        Instant deletionDueAt,
        Instant deletedAt,
        /** Gym logo in external image storage (M6.3); null when none. */
        String logoUrl,
        /** The gym that referred this one (W2); null when none. */
        Referral referredBy,
        /** Gyms registered with this gym's code (W2). */
        long referralsMade,
        Owner owner,
        List<BranchSummary> branches,
        Usage usage,
        GymSubscriptionDto currentSubscription,
        GymSubscriptionDto upcomingSubscription,
        LocalDate paidUntil
) {

    public record Owner(Long id, String fullName, String email, String phone, String status, Instant lastLoginAt) {}

    public record BranchSummary(Long id, String branchCode, String name, String city, String phone,
                                BranchStatus status, boolean attendanceEnabled, Instant createdAt) {}

    /** Max values come from the current plan; null means no plan or unlimited members. */
    public record Usage(long activeBranches, Integer maxBranches, long activeMembers, Integer maxMembers) {}

    @io.swagger.v3.oas.annotations.media.Schema(name = "GymReferral")
    public record Referral(Long id, String gymCode, String name) {}
}
