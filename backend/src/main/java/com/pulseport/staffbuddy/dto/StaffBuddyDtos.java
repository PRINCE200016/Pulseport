package com.pulseport.staffbuddy.dto;

import com.pulseport.member.BuddyLanguage;
import com.pulseport.staffbuddy.StaffBuddyAction;
import com.pulseport.staffbuddy.StaffBuddyIntent;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Request and response records of /api/v1/staff-buddy (M6.5, D38). */
public final class StaffBuddyDtos {

    private StaffBuddyDtos() {}

    /**
     * Either a free-text {@code message} (answered by the AI) or a quick-question {@code intent} (answered
     * from templates, no AI call and no quota).
     */
    @Schema(name = "StaffBuddyChatRequest")
    public record ChatRequest(
            @Size(max = 1000, message = "Message must be at most 1000 characters") String message,
            StaffBuddyIntent intent,
            @Schema(description = "Owner only: look at one branch; ignored for other roles") Long branchId,
            @Schema(description = "Reply language, ENGLISH by default") BuddyLanguage language) {

        @AssertTrue(message = "Send a message or a quick question")
        @Schema(hidden = true)
        public boolean isMessageOrIntent() {
            return intent != null || (message != null && !message.isBlank());
        }
    }

    /** One action button: the screen to open and how many records it holds (null when not counted). */
    @Schema(name = "StaffBuddyActionItem")
    public record ActionItem(StaffBuddyAction action, Long count) {}

    /** ANNOUNCEMENT: title and text for the New announcement form. REMINDER: a message staff can copy and send. */
    @Schema(name = "StaffBuddyDraft")
    public record Draft(String kind, String title, String text) {
        public static final String ANNOUNCEMENT = "ANNOUNCEMENT";
        public static final String REMINDER = "REMINDER";
    }

    /**
     * @param fallback  true when the AI could not answer and a fixed text was used
     * @param remaining AI replies left today for this user (quick questions never use one)
     */
    @Schema(name = "StaffBuddyReply")
    public record Reply(String reply, List<ActionItem> actions, Draft draft, boolean fallback, int remaining) {}

    /** The daily brief on the staff dashboards: template text, no AI. */
    @Schema(name = "StaffBuddyBrief")
    public record Brief(LocalDate date, String scope, String text, List<ActionItem> actions) {}

    @Schema(name = "StaffBuddyUsage")
    public record Usage(LocalDate date, int used, int limit, int remaining, boolean planEnabled, boolean consentGiven) {}

    @Schema(name = "StaffBuddyMessage")
    public record Message(Long id, String sender, String content, Instant createdAt) {}

    @Schema(name = "StaffBuddyConsentRequest")
    public record ConsentRequest(@NotNull(message = "consent is required") Boolean consent) {}
}
