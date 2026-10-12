package com.pulseport.member;

import com.pulseport.common.ApiResponse;
import com.pulseport.health.WorkoutTypeService;
import com.pulseport.health.dto.WorkoutTypeDto;
import com.pulseport.member.dto.GoalsDto;
import com.pulseport.member.dto.HomeDto;
import com.pulseport.member.dto.MeProfileDto;
import com.pulseport.member.dto.MyMembershipDto;
import com.pulseport.member.dto.MySettingsRequest;
import com.pulseport.member.dto.UpdateMyProfileRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Member - me", description = "The member's own profile, settings, goals, membership and Home screen")
public class MeController {

    private final MeService meService;
    private final WorkoutTypeService workoutTypeService;

    @GetMapping("/home")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Home screen in one call",
            description = "Today's activity, goals, consent flag, membership alert, unread notifications and the current "
                    + "streak in days (today not logged yet keeps it; a missed day resets it to 0). buddyMessage is "
                    + "Pulsy's template message: a morning greeting (or a comeback nudge after more than 7 idle days) before today's "
                    + "first log, afterwards a streak, goal or log reaction.")
    public ApiResponse<HomeDto> home() {
        return ApiResponse.success(meService.home());
    }

    @GetMapping("/profile")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My profile", description = "Account, health profile, goals, consents and Buddy settings.")
    public ApiResponse<MeProfileDto> profile() {
        return ApiResponse.success(meService.profile());
    }

    @PutMapping("/profile")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Update my profile", description = "Name, phone, gender, birth date, height, fitness goal, emergency contact.")
    public ApiResponse<MeProfileDto> updateProfile(@Valid @RequestBody UpdateMyProfileRequest request) {
        return ApiResponse.success(meService.updateProfile(request), "Profile updated");
    }

    @PutMapping("/settings")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Update my settings",
            description = "Any of: uiLanguage (en, hi), buddyLanguage, buddyName, healthDataConsent, aiConsent. Fields not sent "
                    + "are unchanged.")
    public ApiResponse<MeProfileDto> updateSettings(@Valid @RequestBody MySettingsRequest request) {
        return ApiResponse.success(meService.updateSettings(request), "Settings updated");
    }

    @GetMapping("/goals")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My goals")
    public ApiResponse<GoalsDto> goals() {
        return ApiResponse.success(meService.goals());
    }

    @PutMapping("/goals")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Update my goals", description = "Steps 1000-100000, sleep 180-720 minutes, water 1-30 glasses.")
    public ApiResponse<GoalsDto> updateGoals(@Valid @RequestBody GoalsDto request) {
        return ApiResponse.success(meService.updateGoals(request), "Goals updated");
    }

    @GetMapping("/membership")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My membership", description = "Coverage today, current and next membership, and the history.")
    public ApiResponse<MyMembershipDto> membership() {
        return ApiResponse.success(meService.membership());
    }

    @GetMapping("/workout-types")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Workout types to choose from", description = "Active types, by name.")
    public ApiResponse<List<WorkoutTypeDto>> workoutTypes() {
        return ApiResponse.success(workoutTypeService.active());
    }
}
