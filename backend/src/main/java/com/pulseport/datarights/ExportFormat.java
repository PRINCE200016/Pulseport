package com.pulseport.datarights;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;

import java.util.List;
import java.util.Locale;

/** File format of the member's own data export (spec 9.8: JSON or Excel). */
public enum ExportFormat {
    JSON("application/json", "json"),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

    private final String mediaType;
    private final String extension;

    ExportFormat(String mediaType, String extension) {
        this.mediaType = mediaType;
        this.extension = extension;
    }

    public String mediaType() {
        return mediaType;
    }

    public String extension() {
        return extension;
    }

    public static ExportFormat parse(String value) {
        return switch (value == null ? "" : value.toLowerCase(Locale.ROOT)) {
            case "json" -> JSON;
            case "xlsx" -> XLSX;
            default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "format must be json or xlsx",
                    List.of(new ApiResponse.FieldErrorItem("format", "Use json or xlsx")));
        };
    }
}
