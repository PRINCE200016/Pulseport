package com.pulseport.memberreport;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;

/** The member's reports from Pulsy (D97). */
public final class MemberReportDtos {

    private MemberReportDtos() {}

    @Schema(name = "MemberReportSummaryDto")
    public record SummaryDto(Long id, ReportPeriod period, LocalDate periodStart, LocalDate periodEnd, MemberReport.Source source,
                             String language, Instant createdAt, int visitDays, int workoutSessions, int xpEarned) {}

    /** content is in the report's language; source AI when Pulsy's AI wrote it, RULES for the fallback. */
    @Schema(name = "MemberReportDto")
    public record ReportDto(Long id, ReportPeriod period, LocalDate periodStart, LocalDate periodEnd, MemberReport.Source source,
                            String language, Instant createdAt, ReportStats stats, ReportContent content) {}

    @Schema(name = "MemberReportSettingsDto")
    public record SettingsDto(boolean emailEnabled) {}

    @Schema(name = "MemberReportSettingsRequest")
    public record SettingsRequest(@NotNull Boolean emailEnabled) {}

    /** A link that opens the PDF without signing in, valid until expiresAt (5 minutes). */
    @Schema(name = "MemberReportLinkDto")
    public record LinkDto(String url, Instant expiresAt) {}
}
