package com.pulseport.enquiry.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import com.pulseport.enquiry.Enquiry;
import com.pulseport.enquiry.EnquiryNote;
import com.pulseport.enquiry.EnquirySource;
import com.pulseport.enquiry.EnquiryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Requests and responses of /manage/enquiries (M7.2). */
public final class EnquiryDtos {

    private EnquiryDtos() {}

    /** POST /manage/enquiries. The Gym Owner names the branch; a Branch Admin's own branch is used. */
    @Schema(name = "CreateEnquiryRequest")
    public record CreateRequest(
            Long branchId,
            @NotBlank(message = "Name is required") @Size(max = 100, message = "Name can be at most 100 characters") String name,
            @NotBlank(message = "Phone is required")
            @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
            @Email(message = "Invalid email format") @Size(max = 160) String email,
            @NotNull(message = "Source is required") EnquirySource source,
            @Size(max = 200, message = "Interest can be at most 200 characters") String interest,
            LocalDate nextFollowUp,
            @Size(max = 500, message = "A note can be at most 500 characters") String note
    ) {}

    /** PUT /manage/enquiries/{id}: contact details and the next follow-up. */
    @Schema(name = "UpdateEnquiryRequest")
    public record UpdateRequest(
            @NotBlank(message = "Name is required") @Size(max = 100, message = "Name can be at most 100 characters") String name,
            @NotBlank(message = "Phone is required")
            @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
            @Email(message = "Invalid email format") @Size(max = 160) String email,
            @NotNull(message = "Source is required") EnquirySource source,
            @Size(max = 200, message = "Interest can be at most 200 characters") String interest,
            LocalDate nextFollowUp
    ) {}

    /** PATCH /manage/enquiries/{id}/status. LOST needs a reason; JOINED may link the new member. */
    @Schema(name = "EnquiryStatusRequest")
    public record StatusRequest(
            @NotNull(message = "Status is required") EnquiryStatus status,
            @Size(max = 200, message = "Reason can be at most 200 characters") String lostReason,
            LocalDate nextFollowUp,
            Long memberId
    ) {}

    /** POST /manage/enquiries/{id}/notes. */
    @Schema(name = "EnquiryNoteRequest")
    public record NoteRequest(
            @NotBlank(message = "Note is required") @Size(max = 500, message = "A note can be at most 500 characters") String note,
            LocalDate nextFollowUp
    ) {}

    /** POST /manage/enquiries/{id}/trial: a free trial pass of 1-7 days from startDate (default today). */
    @Schema(name = "TrialPassRequest")
    public record TrialRequest(
            @NotNull(message = "Days are required") @Min(value = 1, message = "A trial is 1 to 7 days")
            @Max(value = 7, message = "A trial is 1 to 7 days") Integer days,
            LocalDate startDate
    ) {}

    @Schema(name = "EnquiryDto")
    public record EnquiryDto(Long id, Long gymId, Long branchId, String branchName, String name, String phone, String email,
                             EnquirySource source, String interest, EnquiryStatus status, LocalDate nextFollowUp,
                             boolean overdue, String lostReason, String trialCode, LocalDate trialStart, LocalDate trialEnd,
                             Long memberId, Instant createdAt, Instant updatedAt) {
        public static EnquiryDto from(Enquiry e, String branchName, LocalDate today) {
            boolean overdue = e.getStatus().open() && e.getNextFollowUp() != null && e.getNextFollowUp().isBefore(today);
            return new EnquiryDto(e.getId(), e.getGymId(), e.getBranchId(), branchName, e.getName(), e.getPhone(), e.getEmail(),
                    e.getSource(), e.getInterest(), e.getStatus(), e.getNextFollowUp(), overdue, e.getLostReason(),
                    e.getTrialCode(), e.getTrialStart(), e.getTrialEnd(), e.getMemberId(), e.getCreatedAt(), e.getUpdatedAt());
        }
    }

    @Schema(name = "EnquiryNoteDto")
    public record NoteDto(Long id, String note, Long createdBy, String createdByName, Instant createdAt) {
        public static NoteDto from(EnquiryNote n, String createdByName) {
            return new NoteDto(n.getId(), n.getNote(), n.getCreatedBy(), createdByName, n.getCreatedAt());
        }
    }

    @Schema(name = "EnquiryDetailDto")
    public record DetailDto(EnquiryDto enquiry, List<NoteDto> notes) {}

    /** A day a trial pass holder checked in (D76). */
    @Schema(name = "TrialVisitDto")
    public record TrialVisitDto(LocalDate date, Instant checkInAt) {}

    /** Counts for the list tabs and the dashboard tile. */
    @Schema(name = "EnquirySummaryDto")
    public record SummaryDto(Map<EnquiryStatus, Long> byStatus, long dueToday, long overdue, long open) {}
}
