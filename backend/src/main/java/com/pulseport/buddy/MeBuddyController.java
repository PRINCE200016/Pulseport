package com.pulseport.buddy;

import com.pulseport.buddy.dto.BuddyChatRequest;
import com.pulseport.buddy.dto.BuddyChatResponse;
import com.pulseport.buddy.dto.BuddyMessagesDto;
import com.pulseport.buddy.dto.BuddyUsageDto;
import com.pulseport.buddy.dto.WeeklyRecapDto;
import com.pulseport.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Member - Pulse Buddy", description = "Chat with the AI buddy and the weekly recap (M5.3)")
public class MeBuddyController {

    private final BuddyChatService chatService;
    private final WeeklyRecapService weeklyRecapService;

    @PostMapping("/buddy/chat")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Chat with Pulse Buddy",
            description = "type TEXT, LOG_PROPOSAL (validated values to confirm; saved only through the log endpoints) or "
                    + "FALLBACK (AI unavailable, template reply, not counted). 403 AI_DISABLED when the gym's plan has no "
                    + "Buddy; 422 CONSENT_REQUIRED without AI consent; 429 AI_LIMIT_REACHED (message = the Buddy's "
                    + "limit message) at the daily limit or the platform cap.")
    public ApiResponse<BuddyChatResponse> chat(@Valid @RequestBody BuddyChatRequest request) {
        return ApiResponse.success(chatService.chat(request.message()));
    }

    @GetMapping("/buddy/messages")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My chat history",
            description = "Oldest first, newest page by default; before = nextBefore of the previous page. size 1-100 (30). "
                    + "Messages are kept 30 days.")
    public ApiResponse<BuddyMessagesDto> messages(@RequestParam(required = false) Long before,
                                                  @RequestParam(required = false) Integer size) {
        return ApiResponse.success(chatService.messages(before, size));
    }

    @GetMapping("/buddy/usage")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My Buddy usage today", description = "Messages used and left today, plan and consent flags.")
    public ApiResponse<BuddyUsageDto> usage() {
        return ApiResponse.success(chatService.usage());
    }

    @DeleteMapping("/buddy/messages")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Clear my chat", description = "Deletes all of the caller's chat messages; usage is kept.")
    public ApiResponse<Void> clear() {
        chatService.clear();
        return ApiResponse.success(null, "Chat cleared");
    }

    @GetMapping("/weekly-recap")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Last week's recap",
            description = "AI text written on the first open of the week and cached (source AI), else a numbers-only "
                    + "template (source TEMPLATE). Never fails because of the AI provider.")
    public ApiResponse<WeeklyRecapDto> weeklyRecap() {
        return ApiResponse.success(weeklyRecapService.lastWeek());
    }
}
