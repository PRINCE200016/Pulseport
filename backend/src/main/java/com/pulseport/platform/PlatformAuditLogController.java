package com.pulseport.platform;

import com.pulseport.audit.AuditLogQueryService;
import com.pulseport.audit.dto.AuditLogDto;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/platform/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - audit log", description = "History of administrative actions")
public class PlatformAuditLogController {

    private final AuditLogQueryService auditLogQueryService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Search the audit log",
            description = "Filters: gymId, action (e.g. GYM_APPROVED), from and to (inclusive dates, ISO yyyy-MM-dd, "
                    + "India time). Newest first by default; paginated.")
    public ApiResponse<PageResponse<AuditLogDto>> search(
            @RequestParam(required = false) Long gymId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.success(auditLogQueryService.search(gymId, action, from, to, pageable));
    }
}
