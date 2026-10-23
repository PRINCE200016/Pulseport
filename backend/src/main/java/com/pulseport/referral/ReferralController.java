package com.pulseport.referral;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.referral.ReferralDtos.ManageReferralDto;
import com.pulseport.referral.ReferralDtos.MyReferralsDto;
import com.pulseport.referral.ReferralDtos.SettingsRequest;
import com.pulseport.referral.ReferralDtos.SummaryDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Referrals", description = "Member referral codes and bonus-day rewards (M7.8, feature REFERRALS)")
public class ReferralController {

    private static final String GATE = " Needs REFERRALS on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";

    private final ReferralService service;

    @GetMapping("/me/referrals")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My referral code and friends",
            description = "Creates the code on first use. link is the member's branch join page with ?ref=code. Friends show as first name and initial." + GATE)
    public ApiResponse<MyReferralsDto> mine() {
        return ApiResponse.success(service.mine());
    }

    @GetMapping("/manage/referrals")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Referrals, newest first", description = "Branch Admins see friends who joined their branch." + GATE)
    public ApiResponse<PageResponse<ManageReferralDto>> list(@PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(service.list(pageable));
    }

    @GetMapping("/manage/referrals/summary")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Referral totals and the reward", description = "rewardDays 0 means rewards are off." + GATE)
    public ApiResponse<SummaryDto> summary() {
        return ApiResponse.success(service.summary());
    }

    @PutMapping("/owner/referral-settings")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Set the referral reward",
            description = "0 to 60 bonus days per approved friend; 0 turns rewards off. Applies to friends approved from now on." + GATE)
    public ApiResponse<SummaryDto> settings(@Valid @RequestBody SettingsRequest request) {
        return ApiResponse.success(service.updateSettings(request), "Referral reward saved");
    }
}
