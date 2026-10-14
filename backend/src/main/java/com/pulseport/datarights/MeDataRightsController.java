package com.pulseport.datarights;

import com.pulseport.common.ApiResponse;
import com.pulseport.datarights.dto.DeleteRequestBody;
import com.pulseport.datarights.dto.MyDeletionRequestDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Member - data rights", description = "Download my data and request account deletion (spec 12.1)")
public class MeDataRightsController {

    private final MemberDataExportService memberDataExportService;
    private final AccountDeletionService accountDeletionService;

    @GetMapping("/data-export")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Download my data (JSON or XLSX)",
            description = "Everything PulsePort stores about the member: account, profile and consents, memberships, daily logs "
                    + "(with sleep times), workouts, weights, badges, visits, transfers, Buddy chats, recaps and usage, "
                    + "notifications and deletion requests. JSON (default) or XLSX with one sheet per table. Timestamps are "
                    + "UTC. Never includes the password hash. Audited (MEMBER_DATA_EXPORTED).")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The export file", content = {
            @Content(mediaType = "application/json", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    schema = @Schema(type = "string", format = "binary"))})
    public void dataExport(@Parameter(description = "json (default) or xlsx") @RequestParam(defaultValue = "json") String format,
                           HttpServletResponse response) throws IOException {
        MemberDataExportService.MemberExport export = memberDataExportService.prepare(ExportFormat.parse(format));
        response.setContentType(export.format().mediaType());
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(export.fileName()).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        memberDataExportService.write(export, response.getOutputStream());
        response.flushBuffer();
    }

    @GetMapping("/delete-request")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My account deletion request",
            description = "The latest request with its status (PENDING, DONE, REJECTED) and the rejection reason; data is "
                    + "null if the member never asked.")
    public ApiResponse<MyDeletionRequestDto> myDeleteRequest() {
        return ApiResponse.success(accountDeletionService.mine());
    }

    @PostMapping("/delete-request")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Request account deletion",
            description = "Sends the request to the Gym Owner and the Branch Admins of the member's branch (in-app). The "
                    + "optional reason is shown to them. 409 DUPLICATE while a request is pending. When staff approve, the "
                    + "account is anonymised and the member is signed out.")
    public ApiResponse<MyDeletionRequestDto> requestDeletion(@Valid @RequestBody(required = false) DeleteRequestBody body) {
        return ApiResponse.success(accountDeletionService.request(body != null ? body.reason() : null),
                "Deletion request sent");
    }
}
