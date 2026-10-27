package com.pulseport.enquiry;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.enquiry.dto.EnquiryDtos.CreateRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.DetailDto;
import com.pulseport.enquiry.dto.EnquiryDtos.EnquiryDto;
import com.pulseport.enquiry.dto.EnquiryDtos.NoteDto;
import com.pulseport.enquiry.dto.EnquiryDtos.NoteRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.StatusRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.SummaryDto;
import com.pulseport.enquiry.dto.EnquiryDtos.TrialRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.UpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/manage/enquiries")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
@Tag(name = "Enquiries", description = "Walk-in and phone enquiries, follow-ups and trial passes (M7.2, feature ENQUIRIES)")
public class EnquiryController {

    private static final String GATE = " Needs the ENQUIRIES feature on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";

    private final EnquiryService enquiryService;

    @GetMapping
    @Operation(summary = "List enquiries",
            description = "view: DUE (open, follow-up today or earlier), OPEN (default), TRIAL, JOINED, LOST or ALL; q searches name "
                    + "and phone. Gym Owner may pass branchId; a Branch Admin always sees their own branch." + GATE)
    public ApiResponse<PageResponse<EnquiryDto>> list(@RequestParam(required = false) EnquiryService.View view,
                                                      @RequestParam(required = false) Long branchId,
                                                      @RequestParam(required = false) String q,
                                                      @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(enquiryService.list(view, branchId, q, pageable));
    }

    @GetMapping("/summary")
    @Operation(summary = "Enquiry counts", description = "Counts by status plus follow-ups due today and overdue, for tabs and the dashboard." + GATE)
    public ApiResponse<SummaryDto> summary(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(enquiryService.summary(branchId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Enquiry detail", description = "The enquiry and its notes, oldest first. 404 outside the caller's scope." + GATE)
    public ApiResponse<DetailDto> detail(@PathVariable Long id) {
        return ApiResponse.success(enquiryService.detail(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an enquiry",
            description = "Gym Owner: branchId is required. Branch Admin: own branch. With nextFollowUp the status starts as FOLLOW_UP." + GATE)
    public ApiResponse<EnquiryDto> create(@Valid @RequestBody CreateRequest request) {
        return ApiResponse.success(enquiryService.create(request), "Enquiry added");
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit an enquiry", description = "Contact details, source, interest and next follow-up." + GATE)
    public ApiResponse<EnquiryDto> update(@PathVariable Long id, @Valid @RequestBody UpdateRequest request) {
        return ApiResponse.success(enquiryService.update(id, request), "Enquiry updated");
    }

    @PostMapping("/{id}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a follow-up note", description = "Optionally sets the next follow-up date." + GATE)
    public ApiResponse<NoteDto> addNote(@PathVariable Long id, @Valid @RequestBody NoteRequest request) {
        return ApiResponse.success(enquiryService.addNote(id, request), "Note added");
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change an enquiry's status",
            description = "NEW, FOLLOW_UP, JOINED (optional memberId of the new member) or LOST (lostReason required). TRIAL is "
                    + "set by the trial pass action." + GATE)
    public ApiResponse<EnquiryDto> changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return ApiResponse.success(enquiryService.changeStatus(id, request), "Enquiry updated");
    }

    @PostMapping("/{id}/trial")
    @Operation(summary = "Start a trial pass",
            description = "1-7 days from startDate (today by default, never in the past) with a short code; the follow-up moves "
                    + "to the last trial day. 422 INVALID_STATUS_TRANSITION on a closed enquiry." + GATE)
    public ApiResponse<EnquiryDto> startTrial(@PathVariable Long id, @Valid @RequestBody TrialRequest request) {
        return ApiResponse.success(enquiryService.startTrial(id, request), "Trial pass created");
    }

    @GetMapping("/{id}/trial-visits")
    @Operation(summary = "Trial visits", description = "D76: the days the guest checked in with the trial pass, newest first." + GATE)
    public ApiResponse<java.util.List<com.pulseport.enquiry.dto.EnquiryDtos.TrialVisitDto>> trialVisits(@PathVariable Long id) {
        return ApiResponse.success(enquiryService.trialVisits(id));
    }
}
