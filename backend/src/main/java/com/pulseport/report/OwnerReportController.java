package com.pulseport.report;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/owner/reports")
@RequiredArgsConstructor
@Tag(name = "Owner - reports", description = "Excel and PDF report downloads for the Gym Owner (spec 9.6)")
public class OwnerReportController {

    private final OwnerReportService ownerReportService;

    @GetMapping("/{type}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Download a report (XLSX or PDF)",
            description = "type: members (today's member list with membership coverage; from/to are ignored), renewals "
                    + "(memberships ending in from..to that were not renewed; default today to 30 days ahead), branch-summary "
                    + "(per-branch members, renewals due, memberships started and amounts recorded, members who logged; default "
                    + "the last 30 days) or activity (per-member logging aggregates for members with health-data consent, sleep as "
                    + "an average only; default the last 30 days). Range at most 366 days. branchId narrows to one branch of the "
                    + "gym (another gym's branch is 404). At most 50,000 rows for XLSX and 5,000 for PDF, else VALIDATION_ERROR. "
                    + "The file name comes in Content-Disposition. Each download is audited (REPORT_DOWNLOADED).")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The report file", content = {
            @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary"))})
    public void download(
            @Parameter(description = "members, renewals, branch-summary or activity") @PathVariable String type,
            @Parameter(description = "xlsx (default) or pdf") @RequestParam(defaultValue = "xlsx") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long branchId,
            HttpServletResponse response) throws IOException {
        ReportType reportType = ReportType.fromSlug(type)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Unknown report type"));
        ReportFormat reportFormat = switch (format.toLowerCase(Locale.ROOT)) {
            case "xlsx" -> ReportFormat.XLSX;
            case "pdf" -> ReportFormat.PDF;
            default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "format must be xlsx or pdf",
                    List.of(new ApiResponse.FieldErrorItem("format", "Use xlsx or pdf")));
        };
        OwnerReportService.ReportRequest request = ownerReportService.prepare(reportType, reportFormat, from, to, branchId);
        response.setContentType(reportFormat.mediaType());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(request.fileName()).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        ownerReportService.write(request, response.getOutputStream());
        response.flushBuffer();
    }
}
