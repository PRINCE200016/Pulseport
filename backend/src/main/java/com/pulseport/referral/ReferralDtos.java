package com.pulseport.referral;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

/** Referral requests and responses (M7.8). */
public final class ReferralDtos {

    private ReferralDtos() {}

    @Schema(name = "ReferralSettingsRequest")
    public record SettingsRequest(
            @NotNull(message = "Reward days are required") @Min(value = 0, message = "0 to 60 days") @Max(value = 60, message = "0 to 60 days")
            Integer rewardDays) {}

    /** rewardDays 0 means rewards are off. */
    @Schema(name = "ReferralSummaryDto")
    public record SummaryDto(int rewardDays, long total, long pending, long joined, long daysGiven) {}

    @Schema(name = "ManageReferralDto")
    public record ManageReferralDto(Long id, Long referrerId, String referrerName, String referrerCode, Long referredId, String referredName,
                                    String referredStatus, MemberReferral.Status status, Integer rewardDays, Instant createdAt,
                                    Instant rewardedAt) {}

    /** A friend as the referrer sees them: first name and initial only. */
    @Schema(name = "MyReferralDto")
    public record MyReferralDto(String friendName, MemberReferral.Status status, Integer rewardDays, Instant createdAt) {}

    @Schema(name = "MyReferralsDto")
    public record MyReferralsDto(String code, String link, int rewardDays, long daysEarned, List<MyReferralDto> referrals) {}
}
