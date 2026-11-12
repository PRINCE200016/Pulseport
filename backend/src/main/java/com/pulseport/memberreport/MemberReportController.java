package com.pulseport.memberreport;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.memberreport.MemberReportDtos.LinkDto;
import com.pulseport.memberreport.MemberReportDtos.ReportDto;
import com.pulseport.memberreport.MemberReportDtos.SettingsDto;
import com.pulseport.memberreport.MemberReportDtos.SettingsRequest;
import com.pulseport.memberreport.MemberReportDtos.SummaryDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@EnableConfigurationProperties(MemberReportProperties.class)
@Tag(name = "Member - reports", description = "Pulsy's weekly and monthly reports of the member (D97)")
public class MemberReportController {

    private static final String PDF = "application/pdf";

    private final MemberReportService service;

    @GetMapping("/me/reports")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My reports",
            description = "Newest first; period narrows to WEEK (Monday to Sunday) or MONTH. Made by the daily job on Monday and on "
                    + "the 1st in the gym's time zone. source AI when Pulsy's AI wrote the text, RULES for the fallback.")
    public ApiResponse<PageResponse<SummaryDto>> list(@RequestParam(required = false) ReportPeriod period,
                                                      @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(service.mine(period, pageable));
    }

    @GetMapping("/me/reports/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My report", description = "The numbers and Pulsy's text in the report's language. Another member's is 404.")
    public ApiResponse<ReportDto> detail(@PathVariable Long id) {
        return ApiResponse.success(service.mine(id));
    }

    @GetMapping("/me/reports/{id}/pdf")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My report as PDF", description = "In the report's language (D20 fonts).")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The report",
            content = @Content(mediaType = PDF, schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        return pdf(service.myPdf(id));
    }

    @PostMapping("/me/reports/{id}/pdf-link")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Signed link to my report PDF",
            description = "data {url, expiresAt}: the url opens the PDF without a bearer token for 5 minutes (the receipt link "
                    + "pattern, D70), for the Android app. Another member's report is 404.")
    public ApiResponse<LinkDto> link(@PathVariable Long id) {
        return ApiResponse.success(service.myLink(id));
    }

    @GetMapping("/public/reports/{token}")
    @Operation(summary = "Report PDF by signed link", description = "No sign-in. 404 for an expired, altered or unknown link. Not cached.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The report",
            content = @Content(mediaType = PDF, schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> byLink(@PathVariable String token) {
        return pdf(service.bySignedToken(token));
    }

    @GetMapping("/me/reports/settings")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My report email setting", description = "emailEnabled: reports are also emailed with the PDF (default on).")
    public ApiResponse<SettingsDto> settings() {
        return ApiResponse.success(service.settings());
    }

    @PutMapping("/me/reports/settings")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Turn report emails on or off", description = "Reports are still made and shown in the app.")
    public ApiResponse<SettingsDto> updateSettings(@Valid @RequestBody SettingsRequest request) {
        return ApiResponse.success(service.updateSettings(request.emailEnabled()), "Saved");
    }

    private static ResponseEntity<byte[]> pdf(MemberReportService.Pdf pdf) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(pdf.fileName()).build().toString())
                .body(pdf.content());
    }
}
