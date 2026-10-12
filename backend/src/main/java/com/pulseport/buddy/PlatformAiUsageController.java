package com.pulseport.buddy;

import com.pulseport.buddy.ai.AiProperties;
import com.pulseport.buddy.dto.AiUsageReportDto;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PlatformTime;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/platform/ai-usage")
@RequiredArgsConstructor
@Tag(name = "Platform - AI usage", description = "Pulse Buddy AI calls per day and gym (no message content)")
public class PlatformAiUsageController {

    static final int MAX_DAYS = 92;

    private final AiUsageRepository usageRepository;
    private final AiProperties properties;
    private final Clock clock;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Transactional(readOnly = true)
    @Operation(summary = "AI usage", description = "Daily totals and per-gym totals; default the last 30 days, at most 92.")
    public ApiResponse<AiUsageReportDto> report(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate today = PlatformTime.today(clock);
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : end.minusDays(29);
        if (start.isAfter(end) || start.isBefore(end.minusDays(MAX_DAYS - 1))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Choose a range of at most 92 days, with from before to",
                    List.of(new com.pulseport.common.ApiResponse.FieldErrorItem("from", "Choose at most 92 days, from before to")));
        }
        List<AiUsageReportDto.Day> days = usageRepository.byDay(start, end).stream()
                .map(r -> new AiUsageReportDto.Day(date(r[0]), num(r[1]), num(r[2]), num(r[3]), num(r[4]))).toList();
        List<AiUsageReportDto.Gym> gyms = usageRepository.byGym(start, end).stream()
                .map(r -> new AiUsageReportDto.Gym(num(r[0]), (String) r[1], (String) r[2], num(r[3]), num(r[4]), num(r[5]), num(r[6])))
                .toList();
        return ApiResponse.success(new AiUsageReportDto(start, end,
                days.stream().mapToLong(AiUsageReportDto.Day::requests).sum(),
                days.stream().mapToLong(AiUsageReportDto.Day::recaps).sum(),
                days.stream().mapToLong(AiUsageReportDto.Day::tokens).sum(),
                usageRepository.platformCallsOn(today), properties.globalDailyCap(), days, gyms));
    }

    private static long num(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private static LocalDate date(Object value) {
        return value instanceof Date d ? d.toLocalDate() : (LocalDate) value;
    }
}
