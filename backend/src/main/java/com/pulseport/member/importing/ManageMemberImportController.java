package com.pulseport.member.importing;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.member.dto.ImportCheckDto;
import com.pulseport.member.dto.ImportResultDto;
import com.pulseport.security.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/manage/members/import")
@RequiredArgsConstructor
@Tag(name = "Manage - member import", description = "Bulk import of existing members from a spreadsheet (spec Appendix D)")
public class ManageMemberImportController {

    static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    static final long MAX_FILE_BYTES = 2L * 1024 * 1024;

    private final MemberImportService memberImportService;
    private final ImportErrorFiles errorFiles;

    @GetMapping("/template")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Import template (.xlsx)", description = "The Members sheet with the column headers and an Instructions sheet.")
    public ResponseEntity<byte[]> template() {
        return xlsx(memberImportService.template(), "syno-member-import-template.xlsx");
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Import members",
            description = "Multipart field 'file' (.xlsx, at most 2 MB and 1000 member rows). Gym Owner: branchId is required; "
                    + "Branch Admin: always their own branch. Valid rows become ACTIVE members with codes and memberships and "
                    + "receive a set-password email; rejected rows are listed and downloadable as an error file for one hour. "
                    + "A phone another member of the gym or an earlier row uses is rejected unless allowDuplicatePhones=true (D68).")
    public ApiResponse<ImportResultDto> importMembers(@RequestPart("file") MultipartFile file,
                                                     @RequestParam(required = false) Long branchId,
                                                     @RequestParam(defaultValue = "false") boolean allowDuplicatePhones) {
        byte[] content = content(file);
        ImportResultDto result = memberImportService.importMembers(content, branchId, allowDuplicatePhones);
        return ApiResponse.success(result, "%d imported, %d rejected".formatted(result.imported(), result.rejected()));
    }

    @PostMapping(path = "/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Check an import file (dry run)",
            description = "D68: the same file and branchId as the import; nothing is saved. Returns the rows the import would "
                    + "reject and, per row, phones another member of the gym (as far as the caller may see them) or an earlier "
                    + "row already uses. Import them with allowDuplicatePhones=true.")
    public ApiResponse<ImportCheckDto> check(@RequestPart("file") MultipartFile file,
                                             @RequestParam(required = false) Long branchId) {
        return ApiResponse.success(memberImportService.check(content(file), branchId));
    }

    private static byte[] content(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw fileError("Choose a file to upload");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw fileError("The file is larger than 2 MB");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GetMapping("/errors/{id}")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Error file of an import (.xlsx)",
            description = "The rejected rows with the row number and reason. Available for one hour, only to the same gym.")
    public ResponseEntity<byte[]> errors(@PathVariable String id) {
        byte[] content = errorFiles.get(id, TenantContext.getGymId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "This error file is no longer available"));
        return xlsx(content, "syno-import-errors.xlsx");
    }

    private static ResponseEntity<byte[]> xlsx(byte[] content, String filename) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(content);
    }

    private static BusinessException fileError(String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem("file", message)));
    }
}
