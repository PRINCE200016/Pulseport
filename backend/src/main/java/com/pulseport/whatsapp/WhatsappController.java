package com.pulseport.whatsapp;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.security.TenantContext;
import com.pulseport.whatsapp.dto.WhatsappDtos.ReminderRow;
import com.pulseport.whatsapp.dto.WhatsappDtos.SendDto;
import com.pulseport.whatsapp.dto.WhatsappDtos.SendRequest;
import com.pulseport.whatsapp.dto.WhatsappDtos.SummaryDto;
import com.pulseport.whatsapp.dto.WhatsappDtos.TemplateDto;
import com.pulseport.whatsapp.dto.WhatsappDtos.TemplateRequest;
import com.pulseport.whatsapp.dto.WhatsappDtos.TemplatesDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/manage/whatsapp")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
@Tag(name = "WhatsApp reminders", description = "One-tap wa.me reminders with gym templates (M7.11, D50, D57, feature WHATSAPP_TOOLS)")
public class WhatsappController {

    private static final String GATE = " Needs the WHATSAPP_TOOLS feature on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";

    private final WhatsappService whatsappService;

    @GetMapping("/summary")
    @Operation(summary = "Reminder list counts",
            description = "Rows per list with the default windows (renewals 7 days, expired 30, inactive 7). FOLLOW_UP is 0 and "
                    + "followUpsAvailable false without the ENQUIRIES feature. Gym Owner: optional branchId; Branch Admin: own branch." + GATE)
    public ApiResponse<SummaryDto> summary(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(whatsappService.summary(branchId));
    }

    @GetMapping("/lists/{kind}")
    @Operation(summary = "One reminder list",
            description = "Rows with the message already written from the gym's template, in the member's app language unless "
                    + "language is given (enquiries: English). days (1-90): renewal window, expired look-back or days inactive. "
                    + "sentAt and sentByName show who already opened WhatsApp for this occasion. FOLLOW_UP also needs ENQUIRIES." + GATE)
    public ApiResponse<PageResponse<ReminderRow>> list(@PathVariable WhatsappKind kind,
                                                       @RequestParam(required = false) Long branchId,
                                                       @RequestParam(required = false) Integer days,
                                                       @RequestParam(required = false) TemplateLanguage language,
                                                       @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(whatsappService.list(kind, branchId, days, language, pageable));
    }

    @PostMapping("/sends")
    @Operation(summary = "Record a reminder sent",
            description = "Call when WhatsApp is opened for a row (kind, targetId and refKey from the list). Repeating it keeps the "
                    + "first record. 404 when the member or enquiry is outside the caller's scope." + GATE)
    public ApiResponse<SendDto> send(@Valid @RequestBody SendRequest request) {
        return ApiResponse.success(whatsappService.send(TenantContext.getGymId(), request), "Reminder recorded");
    }

    @GetMapping("/templates")
    @Operation(summary = "Reminder templates",
            description = "Every list in English and Hindi: the gym's wording where set (custom), else the built-in one, plus the "
                    + "placeholders: {name} {plan} {date} {days} {gym} {branch}." + GATE)
    public ApiResponse<TemplatesDto> templates() {
        return ApiResponse.success(whatsappService.templates());
    }

    @PutMapping("/templates/{kind}/{language}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Edit a reminder template",
            description = "Gym Owner only. Up to 600 characters; an unknown placeholder is a field error on body. A blank body (or "
                    + "the built-in text) goes back to the built-in wording." + GATE)
    public ApiResponse<TemplateDto> updateTemplate(@PathVariable WhatsappKind kind, @PathVariable TemplateLanguage language,
                                                   @Valid @RequestBody TemplateRequest request) {
        return ApiResponse.success(whatsappService.updateTemplate(TenantContext.getGymId(), kind, language, request), "Template saved");
    }
}
