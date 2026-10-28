package com.pulseport.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** The owner's monthly report email setting (D84). lastSentFor: the last month handled (YYYY-MM), or null. */
@Schema(name = "MonthlyReportSettingDto")
public record MonthlyReportSettingDto(boolean enabled, String lastSentFor) {

    @Schema(name = "MonthlyReportSettingRequest")
    public record Request(@NotNull Boolean enabled) {}
}
