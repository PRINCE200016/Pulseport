package com.pulseport.member.dto;

import java.util.List;

/**
 * Result of a member import. errorFileId is null when every row was imported; errors lists at most
 * the first 100 rejected rows (the error file has all of them).
 */
public record ImportResultDto(Long gymId, Long branchId, int totalRows, int imported, int rejected, String errorFileId,
                              List<RowError> errors) {

    /**
     * row is the spreadsheet row number (the header is row 1). values: the row's cells as read, by column key
     * (D82); fieldErrors: the bad cell, empty for a row-level problem (duplicate, member limit).
     */
    public record RowError(int row, String email, String reason, java.util.Map<String, String> values,
                           List<com.pulseport.common.ApiResponse.FieldErrorItem> fieldErrors) {}
}
