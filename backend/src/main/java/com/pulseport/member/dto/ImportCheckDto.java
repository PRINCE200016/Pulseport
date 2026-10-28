package com.pulseport.member.dto;

import java.util.List;

/**
 * Dry run of a member import (D68): nothing is saved. importable counts the rows the import would add
 * with allowDuplicatePhones true (the member limit aside); errors lists at most the first 100 rows it
 * would reject anyway. phoneWarnings lists every row whose phone another member of the gym, or an
 * earlier row of the file, already uses: without allowDuplicatePhones the import rejects those rows.
 * memberSlotsLeft is null when the plan has no member limit. columns: the template columns in order;
 * errorFileId: the rejected rows as a workbook (GET /manage/members/import/errors/{id}), null when none (D82).
 */
public record ImportCheckDto(Long branchId, int totalRows, int importable, int rejected, Long memberSlotsLeft,
                             List<ImportResultDto.RowError> errors, List<PhoneWarning> phoneWarnings, List<Column> columns,
                             String errorFileId) {

    /** A template column (D82): key as in values and fieldErrors, label for the table header. */
    public record Column(String key, String label) {}

    /** sameAsRow: the earlier row of the file with this phone, or null; match: members of the gym using it, or null. */
    public record PhoneWarning(int row, String email, String phone, Integer sameAsRow, PhoneMatchDto match) {}
}
