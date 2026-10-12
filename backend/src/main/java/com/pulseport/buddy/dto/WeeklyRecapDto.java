package com.pulseport.buddy.dto;

import java.time.Instant;
import java.time.LocalDate;

/**
 * GET /me/weekly-recap: a short recap of last week (Monday to Sunday). aiGenerated true means the
 * text was written by the AI and cached for the week; false means a numbers-only template that is
 * built again on every request until the AI is available.
 */
public record WeeklyRecapDto(LocalDate weekStart, LocalDate weekEnd, String content, boolean aiGenerated, Instant generatedAt) {}
