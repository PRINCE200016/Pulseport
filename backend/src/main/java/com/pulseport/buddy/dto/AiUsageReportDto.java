package com.pulseport.buddy.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

/**
 * GET /platform/ai-usage: AI calls per day and per gym (no message content). requests are successful
 * chat replies, recaps are AI weekly recaps; both count towards globalDailyCap. todayCalls is today's
 * platform total against that cap.
 */
public record AiUsageReportDto(LocalDate from, LocalDate to, long totalRequests, long totalRecaps, long totalTokens,
                               long todayCalls, int globalDailyCap, List<Day> days, List<Gym> gyms) {

    @Schema(name = "AiUsageDay")
    public record Day(LocalDate date, long requests, long recaps, long tokens, long members) {}

    @Schema(name = "AiUsageGym")
    public record Gym(Long gymId, String gymCode, String gymName, long requests, long recaps, long tokens, long members) {}
}
