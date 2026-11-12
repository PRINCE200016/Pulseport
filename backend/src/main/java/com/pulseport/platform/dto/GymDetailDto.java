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

    /**
     * D96: address, geofence on or off, member counts (pending, active and their total with inactive;
     * never member details), joinUrl (the branch's own member self-registration link, the one its QR
     * encodes; registrations stay PENDING for the gym's staff) and the branch's admins.
     */
    public record BranchSummary(Long id, String branchCode, String name, String city, String phone,
                                BranchStatus status, boolean attendanceEnabled, Instant createdAt, String address,
                                boolean geofenceEnabled, long activeMembers, long pendingMembers, long totalMembers,
                                String joinUrl, List<BranchAdmin> admins) {}

    /** A Branch Admin of the branch; email may be null (D80). */
    @io.swagger.v3.oas.annotations.media.Schema(name = "PlatformBranchAdmin")
    public record BranchAdmin(Long id, String fullName, String staffCode, String email, String phone, String status) {}

    /** Max values come from the current plan; null means no plan or unlimited members. */
    public record Usage(long activeBranches, Integer maxBranches, long activeMembers, Integer maxMembers) {}

    @io.swagger.v3.oas.annotations.media.Schema(name = "GymReferral")
    public record Referral(Long id, String gymCode, String name) {}
}
