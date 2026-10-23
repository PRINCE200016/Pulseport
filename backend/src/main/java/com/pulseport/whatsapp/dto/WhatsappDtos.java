package com.pulseport.whatsapp.dto;

import com.pulseport.whatsapp.TemplateLanguage;
import com.pulseport.whatsapp.WhatsappKind;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Requests and responses of the WhatsApp one-tap reminders (M7.11). */
public final class WhatsappDtos {

    private WhatsappDtos() {}

    /**
     * One person to message. targetId is the member's user id, or the enquiry id for FOLLOW_UP.
     * phone is 10 digits or null (no number: nothing to open). refKey names this occasion; send it
     * back with POST /sends. sentAt is set when someone already messaged this occasion.
     */
    @Schema(name = "WhatsappReminderRow")
    public record ReminderRow(WhatsappKind kind, Long targetId, String name, String phone, Long branchId, String branchName,
                              String planName, LocalDate date, Long days, String refKey, TemplateLanguage language,
                              String message, Instant sentAt, String sentByName) {}

    /** Rows per list for the tabs; followUpsAvailable is false without the ENQUIRIES feature (FOLLOW_UP is then 0). */
    @Schema(name = "WhatsappSummary")
    public record SummaryDto(Map<WhatsappKind, Long> counts, boolean followUpsAvailable) {}

    @Schema(name = "WhatsappSendRequest")
    public record SendRequest(
            @NotNull(message = "kind is required") WhatsappKind kind,
            @NotNull(message = "targetId is required") Long targetId,
            @NotBlank(message = "refKey is required") @Pattern(regexp = "[A-Za-z0-9-]{1,40}", message = "Invalid refKey") String refKey) {}

    @Schema(name = "WhatsappSend")
    public record SendDto(WhatsappKind kind, Long targetId, String refKey, Instant sentAt, String sentByName) {}

    /** custom is false while the built-in wording (defaultBody) applies. */
    @Schema(name = "WhatsappTemplate")
    public record TemplateDto(WhatsappKind kind, TemplateLanguage language, String body, String defaultBody, boolean custom,
                              Instant updatedAt) {}

    @Schema(name = "WhatsappTemplates")
    public record TemplatesDto(List<TemplateDto> templates, List<String> placeholders) {}

    /** Blank body goes back to the built-in wording. */
    @Schema(name = "WhatsappTemplateRequest")
    public record TemplateRequest(@Size(max = 600, message = "At most 600 characters") String body) {}
}
