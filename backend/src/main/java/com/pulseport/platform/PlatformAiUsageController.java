package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.platform.dto.AiUsageReportDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/platform/ai-usage")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - AI usage", description = "Pulse Buddy usage across gyms")
public class PlatformAiUsageController {

    private final PlatformAiUsageService aiUsageService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "AI usage per gym and day",
            description = "Successful Pulse Buddy chat calls and their tokens per day (every day of the range, zero days "
                    + "included) and per gym, with totals and the platform's daily cap. Defaults to the last 30 days; "
                    + "the range is at most 92 days (else 400 VALIDATION_ERROR on to). An unknown gymId is 404.")
    public ApiResponse<AiUsageReportDto> report(
            @Parameter(description = "First day (default: 29 days before to)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day (default: today, India time)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Limit the report to one gym")
            @RequestParam(required = false) Long gymId) {
        return ApiResponse.success(aiUsageService.report(from, to, gymId));
    }
}
