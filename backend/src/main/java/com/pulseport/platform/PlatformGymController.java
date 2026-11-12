package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PublicUrls;
import com.pulseport.report.PosterContent;
import com.pulseport.report.QrCodeService;
import com.pulseport.datarights.GymDataExportService;
import com.pulseport.platform.dto.DeleteGymRequest;
import com.pulseport.platform.dto.GymDeletedDto;
import com.pulseport.platform.dto.GymDeletionStatusDto;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import java.io.IOException;
import com.pulseport.platform.dto.ApproveGymRequest;
import com.pulseport.platform.dto.CreateGymRequest;
import com.pulseport.registration.GymRegistrationService;
import org.springframework.http.HttpStatus;
import com.pulseport.platform.dto.GymDecisionResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.GymAction;
import com.pulseport.gym.GymStatus;
import com.pulseport.platform.dto.GymDetailDto;
import com.pulseport.platform.dto.GymListItemDto;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import com.pulseport.platform.dto.GymStatusResponse;
import com.pulseport.platform.dto.OptionalNoteRequest;
import com.pulseport.platform.dto.ReasonRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/platform/gyms")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - gyms", description = "Platform Admin management of gyms")
public class PlatformGymController {

    private final PlatformGymService platformGymService;
    private final PlatformGymQueryService platformGymQueryService;
    private final GymRegistrationService gymRegistrationService;
    private final GymDataExportService gymDataExportService;
    private final GymDeletionService gymDeletionService;
    private final QrCodeService qrCodeService;
    private final PublicUrls publicUrls;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "List gyms",
            description = "Filters: status, city (exact, case-insensitive), search (name, owner, email, phone, gym "
                    + "code or city). Paginated, newest first by default; size up to 100. D96: branch and member counts (no member "
                    + "details) and subscriptionStatus.")
    public ApiResponse<PageResponse<GymListItemDto>> list(
            @RequestParam(required = false) GymStatus status,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(platformGymQueryService.list(status, city, search, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Add a gym",
            description = "Same payload as the public registration without the owner password. Creates the gym PENDING "
                    + "(approve it as usual) and emails the owner a set-password link. 409 DUPLICATE on owner.email.")
    public ApiResponse<GymDetailDto> create(@Valid @RequestBody CreateGymRequest request) {
        return ApiResponse.success(platformGymQueryService.detail(gymRegistrationService.createByAdmin(request)), "Gym added");
    }

    @GetMapping("/{gymId}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Gym detail",
            description = "Profile, owner, branches, usage against plan limits, current and upcoming subscription. D96: each "
                    + "branch has its address, geofence on/off, member counts (no member details), its admins and joinUrl, the "
                    + "member self-registration link of the branch (registrations stay PENDING for the gym's staff).")
    public ApiResponse<GymDetailDto> detail(@PathVariable Long gymId) {
        return ApiResponse.success(platformGymQueryService.detail(gymId));
    }

    @GetMapping("/{gymId}/branches/{branchId}/join-qr")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Branch join QR code (PNG)",
            description = "The branch's member self-registration QR, the same one the owner prints (D96). 404 when the branch is "
                    + "not the gym's.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "PNG image",
            content = @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")))
    public org.springframework.http.ResponseEntity<byte[]> joinQr(@PathVariable Long gymId, @PathVariable Long branchId) {
        com.pulseport.gym.Branch branch = platformGymQueryService.branchOf(gymId, branchId);
        return file(qrCodeService.png(publicUrls.branchJoin(branch.getMemberQrToken()), QrCodeService.DEFAULT_PNG_SIZE),
                org.springframework.http.MediaType.IMAGE_PNG, "syno-" + fileCode(branch) + "-qr.png");
    }

    @GetMapping("/{gymId}/branches/{branchId}/join-qr-poster")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Printable branch join poster (PDF)",
            description = "The A4 join poster owners print, for the branch (D96). 404 when the branch is not the gym's.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "PDF poster",
            content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
    public org.springframework.http.ResponseEntity<byte[]> joinPoster(@PathVariable Long gymId, @PathVariable Long branchId) {
        com.pulseport.gym.Branch branch = platformGymQueryService.branchOf(gymId, branchId);
        String gymName = platformGymQueryService.detail(gymId).name();
        byte[] pdf = qrCodeService.poster(PosterContent.join(gymName + " · " + branch.getName(),
                publicUrls.branchJoin(branch.getMemberQrToken())));
        return file(pdf, org.springframework.http.MediaType.APPLICATION_PDF, "syno-" + fileCode(branch) + "-poster.pdf");
    }

    private static String fileCode(com.pulseport.gym.Branch branch) {
        return branch.getBranchCode() != null ? branch.getBranchCode().toLowerCase(java.util.Locale.ROOT) : "branch-" + branch.getId();
    }

    private static org.springframework.http.ResponseEntity<byte[]> file(byte[] body, org.springframework.http.MediaType type,
                                                                        String filename) {
        return org.springframework.http.ResponseEntity.ok().contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }

    @PatchMapping("/{gymId}/approve")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Approve a pending gym",
            description = "Issues the gym and first-branch codes, activates the gym, branch and owner, creates the "
                    + "subscription and emails the owner. 422 INVALID_STATUS_TRANSITION if the gym is not PENDING; "
                    + "400 VALIDATION_ERROR if the plan does not exist or is inactive.")
    public ApiResponse<GymDecisionResponse> approve(@PathVariable Long gymId,
                                                    @Valid @RequestBody ApproveGymRequest request) {
        return ApiResponse.success(platformGymService.approve(gymId, request), "Gym approved");
    }

    @PatchMapping("/{gymId}/reject")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Reject a pending gym",
            description = "Sets the gym and owner to REJECTED with the reason and emails the owner. "
                    + "422 INVALID_STATUS_TRANSITION if the gym is not PENDING.")
    public ApiResponse<GymDecisionResponse> reject(@PathVariable Long gymId,
                                                   @Valid @RequestBody ReasonRequest request) {
        return ApiResponse.success(platformGymService.reject(gymId, request), "Gym rejected");
    }

    @PatchMapping("/{gymId}/hold")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Put a gym on hold",
            description = "Allowed from ACTIVE or GRACE. Users can still log in but only see the hold state. "
                    + "422 INVALID_STATUS_TRANSITION otherwise.")
    public ApiResponse<GymStatusResponse> hold(@PathVariable Long gymId, @Valid @RequestBody ReasonRequest request) {
        return ApiResponse.success(platformGymService.changeStatus(gymId, GymAction.HOLD, request.reason()), "Gym put on hold");
    }

    @PatchMapping("/{gymId}/block")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Block a gym",
            description = "Allowed from ACTIVE, GRACE or ON_HOLD. Users can no longer log in; data is kept. "
                    + "422 INVALID_STATUS_TRANSITION otherwise.")
    public ApiResponse<GymStatusResponse> block(@PathVariable Long gymId, @Valid @RequestBody ReasonRequest request) {
        return ApiResponse.success(platformGymService.changeStatus(gymId, GymAction.BLOCK, request.reason()), "Gym blocked");
    }

    @PatchMapping("/{gymId}/activate")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Reactivate a gym",
            description = "Allowed from GRACE, ON_HOLD or BLOCKED; restores service immediately. The body with an "
                    + "optional note is not required. To extend the paid period, record a subscription instead.")
    public ApiResponse<GymStatusResponse> activate(@PathVariable Long gymId,
                                                   @Valid @RequestBody(required = false) OptionalNoteRequest request) {
        String note = request != null ? request.note() : null;
        return ApiResponse.success(platformGymService.changeStatus(gymId, GymAction.ACTIVATE, note), "Gym activated");
    }

    @GetMapping("/{gymId}/export")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Export all data of a gym (ZIP)",
            description = "A ZIP with one XLSX per table (gym, branches, users, profiles, plans, memberships, subscriptions, "
                    + "logs, badges, visits, announcements, notifications, Buddy chats, transfers, deletion requests) and a "
                    + "README with row counts. Password hashes and QR secrets are left out; timestamps are UTC. Take it "
                    + "before scheduling a deletion (spec 4.9). 422 INVALID_STATUS_TRANSITION once the gym is DELETED. "
                    + "Audited (GYM_DATA_EXPORTED).")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The ZIP file",
            content = @Content(mediaType = "application/zip", schema = @Schema(type = "string", format = "binary")))
    public void export(@PathVariable Long gymId, HttpServletResponse response) throws IOException {
        GymDataExportService.GymExport export = gymDataExportService.prepare(gymId);
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(export.fileName()).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        gymDataExportService.write(export, response.getOutputStream());
        response.flushBuffer();
    }

    @PatchMapping("/{gymId}/schedule-deletion")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Schedule deletion of a gym's data",
            description = "Allowed only from BLOCKED (export the data first). The gym becomes DELETION_SCHEDULED, its users "
                    + "get GYM_PENDING_DELETION and the owner is notified. The daily job deletes the data after "
                    + "deletion_retention_days (deletionDueAt). Optional note. 422 INVALID_STATUS_TRANSITION otherwise.")
    public ApiResponse<GymDeletionStatusDto> scheduleDeletion(@PathVariable Long gymId,
                                                             @Valid @RequestBody(required = false) OptionalNoteRequest request) {
        return ApiResponse.success(gymDeletionService.schedule(gymId, request != null ? request.note() : null),
                "Deletion scheduled");
    }

    @PatchMapping("/{gymId}/cancel-deletion")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Cancel a scheduled deletion",
            description = "Allowed only from DELETION_SCHEDULED; the gym returns to BLOCKED with its data intact. Optional "
                    + "note. 422 INVALID_STATUS_TRANSITION otherwise.")
    public ApiResponse<GymDeletionStatusDto> cancelDeletion(@PathVariable Long gymId,
                                                           @Valid @RequestBody(required = false) OptionalNoteRequest request) {
        return ApiResponse.success(gymDeletionService.cancel(gymId, request != null ? request.note() : null),
                "Deletion cancelled");
    }

    @DeleteMapping("/{gymId}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Delete a gym permanently now",
            description = "Hard delete without waiting for the retention period. Only from DELETION_SCHEDULED (422 "
                    + "INVALID_STATUS_TRANSITION otherwise); confirmName must be the gym's exact name (400 VALIDATION_ERROR). "
                    + "Removes every row of the gym from every table (the audit trail is kept) and the logo; the gym row stays "
                    + "as a DELETED tombstone without contact details. Cannot be undone. Audited (GYM_DELETED).")
    public ApiResponse<GymDeletedDto> delete(@PathVariable Long gymId, @Valid @RequestBody DeleteGymRequest request) {
        return ApiResponse.success(gymDeletionService.deleteNow(gymId, request.confirmName()), "Gym deleted");
    }
}
