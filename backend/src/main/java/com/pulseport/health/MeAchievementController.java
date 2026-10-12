package com.pulseport.health;

import com.pulseport.common.ApiResponse;
import com.pulseport.health.dto.BadgesDto;
import com.pulseport.health.dto.WeeklySummaryDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Member - achievements", description = "The member's streaks, badges and weekly summary")
public class MeAchievementController {

    private final MemberAchievementService achievementService;

    @GetMapping("/badges")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My badges and streaks",
            description = "Current and longest streak, earned badges (oldest first) and locked badges with how to earn them "
                    + "(spec Appendix B).")
    public ApiResponse<BadgesDto> badges() {
        return ApiResponse.success(achievementService.badges());
    }

    @GetMapping("/weekly-summary")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My weekly summary",
            description = "Numbers of a Monday-to-Sunday week in the gym timezone, no AI: week=current (Monday to today, "
                    + "default) or last. Totals, averages over logged days, goal days and streaks.")
    public ApiResponse<WeeklySummaryDto> weeklySummary(@RequestParam(defaultValue = "current") String week) {
        return ApiResponse.success(achievementService.weeklySummary(week));
    }
}
