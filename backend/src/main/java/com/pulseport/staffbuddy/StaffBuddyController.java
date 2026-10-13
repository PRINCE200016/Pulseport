package com.pulseport.staffbuddy;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Brief;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.ChatRequest;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.ConsentRequest;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Message;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Reply;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Usage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/staff-buddy")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN')")
@Tag(name = "Staff Pulsy", description = "Pulsy for the Platform Admin, Gym Owners and Branch Admins (M6.5, D38)")
public class StaffBuddyController {

    private final StaffBuddyService service;

    @GetMapping("/brief")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Today's brief", description = "What needs attention today in the caller's scope, with action buttons. "
            + "Template text: no AI, no consent and no quota needed. branchId: owner only.")
    public ApiResponse<Brief> brief(@RequestParam(required = false) Long branchId,
                                    @Parameter(description = "ENGLISH (default), HINDI or HINGLISH")
                                    @RequestParam(required = false) BuddyLanguage language) {
        return ApiResponse.success(service.brief(branchId, language));
    }

    @PostMapping("/chat")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Ask Pulsy", description = "A quick-question intent is answered from templates (no AI, no quota; an intent "
            + "not available for the role is 400). Free text goes to the AI with the caller's figures only (numbers and gym or branch "
            + "names, never member data): 403 AI_DISABLED without the plan's AI flag (gym staff), 422 CONSENT_REQUIRED without the staff "
            + "AI consent, 429 AI_LIMIT_REACHED after the daily limit; provider failure or a reached cap gives fallback=true. Actions come "
            + "from a fixed per-role list; drafts (gym staff) are never posted by Pulsy.")
    public ApiResponse<Reply> chat(@Valid @RequestBody ChatRequest request) {
        return ApiResponse.success(service.chat(request));
    }

    @GetMapping("/messages")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "My Pulsy chat history", description = "Newest first; kept 30 days.")
    public ApiResponse<PageResponse<Message>> messages(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(service.messages(PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))));
    }

    @DeleteMapping("/messages")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Clear my Pulsy chat history")
    public ApiResponse<Map<String, Integer>> clear() {
        return ApiResponse.success(Map.of("deleted", service.clearMessages().count()));
    }

    @GetMapping("/usage")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "My Pulsy AI usage today", description = "Never errors: plan flag, consent and today's count decide what the "
            + "Pulsy page shows.")
    public ApiResponse<Usage> usage() {
        return ApiResponse.success(service.usage());
    }

    @PutMapping("/consent")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Give or withdraw the Pulsy AI consent", description = "Google processes the questions sent to the AI.")
    public ApiResponse<Usage> consent(@Valid @RequestBody ConsentRequest request) {
        service.setConsent(request.consent());
        return ApiResponse.success(service.usage());
    }
}
