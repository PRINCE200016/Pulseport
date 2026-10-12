package com.pulseport.buddy;

import com.pulseport.buddy.dto.BuddyChatRequest;
import com.pulseport.buddy.dto.BuddyChatResponse;
import com.pulseport.buddy.dto.BuddyMessageDto;
import com.pulseport.buddy.dto.BuddyUsageDto;
import com.pulseport.buddy.dto.WeeklyRecapDto;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Member - Pulse Buddy", description = "Chat with the AI buddy, chat history, daily usage and the weekly recap")
public class BuddyController {

    private final BuddyService buddyService;
    private final WeeklyRecapService weeklyRecapService;

    @PostMapping("/buddy/chat")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Chat with Pulse Buddy",
            description = "Message of at most 1000 characters. Needs ai_buddy_enabled on the gym's plan (else AI_DISABLED) and the "
                    + "member's AI consent (else CONSENT_REQUIRED); each AI reply uses one message of the daily limit (else "
                    + "AI_LIMIT_REACHED). type TEXT, or LOG_PROPOSAL with a checked proposal that is NOT saved: the app saves "
                    + "it through PUT /me/logs/daily/{date} and POST /me/workouts after the member confirms. When the AI is "
                    + "unavailable the reply is a template with fallback=true and no message is used.")
    public ApiResponse<BuddyChatResponse> chat(@Valid @RequestBody BuddyChatRequest request) {
        return ApiResponse.success(buddyService.chat(request));
    }

    @GetMapping("/buddy/messages")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My Pulse Buddy chat history",
            description = "Newest first, paginated (page, size). Messages are kept for 30 days.")
    public ApiResponse<PageResponse<BuddyMessageDto>> messages(@PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(buddyService.messages(pageable));
    }

    @DeleteMapping("/buddy/messages")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Clear my Pulse Buddy chat history", description = "Deletes all of the member's chat messages; returns the count.")
    public ApiResponse<Integer> clearMessages() {
        return ApiResponse.success(buddyService.clearMessages(), "Chat history cleared");
    }

    @GetMapping("/buddy/usage")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My Pulse Buddy usage today",
            description = "Messages used, limit and remaining today (gym timezone), plus whether the plan includes Pulse Buddy and "
                    + "whether the member gave the AI consent.")
    public ApiResponse<BuddyUsageDto> usage() {
        return ApiResponse.success(buddyService.usage());
    }

    @GetMapping("/weekly-recap")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My weekly recap",
            description = "A short recap of last week (Monday to Sunday). Written by the AI once per week and cached "
                    + "(aiGenerated=true); without the plan flag, consent or AI access it is a numbers-only template "
                    + "(aiGenerated=false) that is not cached.")
    public ApiResponse<WeeklyRecapDto> weeklyRecap() {
        return ApiResponse.success(weeklyRecapService.recap());
    }
}
