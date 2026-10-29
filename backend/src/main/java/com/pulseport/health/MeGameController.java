package com.pulseport.health;

import com.pulseport.common.ApiResponse;
import com.pulseport.health.dto.GameDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Member - game", description = "The member's level, XP, streak and stats (member app v3)")
public class MeGameController {

    private final MemberGameService memberGameService;

    @GetMapping("/game")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My level and stats",
            description = "D87: XP from existing data, per day: visit +50, plan workout ticked +40, steps goal +30, water goal +20, "
                    + "sleep logged +10, weight logged +10, mood logged +5. Level n starts at 50·n·(n−1) XP. weekXp (Monday "
                    + "start) and todayXp in the gym timezone; streakDays = consecutive days with XP ending today or yesterday. "
                    + "stats 0-100 over the last 30 days: strength = plan workouts ticked / planned, stamina / recovery / "
                    + "hydration = average steps / sleep / water of logged days against the goal, consistency = visit days × 5.")
    public ApiResponse<GameDto> game() {
        return ApiResponse.success(memberGameService.mine());
    }
}
