package com.pulseport.buddy.dto;

import com.pulseport.health.dto.WeeklySummaryDto;

import java.time.LocalDate;

/**
 * GET /me/weekly-recap: last week's (Monday to Sunday) recap. source AI: written by Pulse Buddy once
 * and cached for the week; TEMPLATE: numbers only (AI off, no consent, nothing logged or provider
 * unavailable; not cached, so a later open may get the AI text).
 */
public record WeeklyRecapDto(LocalDate weekStart, LocalDate weekEnd, String text, String source, WeeklySummaryDto summary) {}
