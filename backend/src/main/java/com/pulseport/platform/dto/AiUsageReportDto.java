package com.pulseport.platform.dto;

import com.pulseport.gym.GymStatus;

import java.time.LocalDate;
import java.util.List;

/**
 * Pulse Buddy usage per gym and day (spec 9.5, M6.1). Requests are successful AI chat calls; weekly
 * recaps are not per-member usage and are counted only in the platform's daily cap.
 *
 * @param from            first day, inclusive (gym time zone dates, as stored)
 * @param to              last day, inclusive
 * @param gymId           the gym the report is limited to, or null for every gym
 * @param globalDailyCap  platform-wide daily limit of AI calls (AI_GLOBAL_DAILY_CAP)
 * @param totals          the whole range
 * @param days            one row per day of the range, oldest first, zero days included
 * @param gyms            gyms with usage in the range, most requests first
 */
public record AiUsageReportDto(
        LocalDate from,
        LocalDate to,
        Long gymId,
        int globalDailyCap,
        AiUsageTotals totals,
        List<AiUsageDay> days,
        List<AiUsageGym> gyms
) {
    public record AiUsageTotals(long requests, long tokens, long members, long gyms) {}

    public record AiUsageDay(LocalDate date, long requests, long tokens) {}

    /** {@code gymCode} is null for a gym that was never approved. */
    public record AiUsageGym(Long gymId, String gymCode, String name, GymStatus status, long requests, long tokens,
                             long members, LocalDate lastUsedOn) {}
}
