package com.pulseport.staffattendance;

import com.pulseport.common.ApiResponse;
import com.pulseport.staffattendance.dto.StaffDtos.PayrollDto;
import com.pulseport.staffattendance.dto.StaffDtos.StaffDayDto;
import com.pulseport.staffattendance.dto.StaffDtos.StaffDayRequest;
import com.pulseport.staffattendance.dto.StaffDtos.StaffMemberDto;
import com.pulseport.staffattendance.dto.StaffDtos.StaffMemberRequest;
import com.pulseport.staffattendance.dto.StaffDtos.StaffMonthDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Staff attendance", description = "Staff records, check-in/out, leave and the monthly payroll summary (M7.9, feature STAFF_ATTENDANCE)")
public class StaffAttendanceController {

    private static final String GATE = " Needs STAFF_ATTENDANCE on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";
    private static final String STAFF = "hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')";
    private static final String OWNER = "hasRole('GYM_OWNER')";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final StaffAttendanceService service;

    @GetMapping("/manage/staff-members")
    @PreAuthorize(STAFF)
    @Operation(summary = "List staff with today's record",
            description = "Active first. Gym Owner: all, or one branch; Branch Admin: own branch, without salaries." + GATE)
    public ApiResponse<List<StaffMemberDto>> list(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(service.list(branchId));
    }

    @PostMapping("/owner/staff-members")
    @PreAuthorize(OWNER)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a staff member",
            description = "branchId required. userId links a branch admin (type BRANCH_ADMIN) and trainerId a trainer (type TRAINER) "
                    + "of the same branch, once each (409 DUPLICATE). weeklyOff: ISO day 1 (Monday) to 7." + GATE)
    public ApiResponse<StaffMemberDto> create(@Valid @RequestBody StaffMemberRequest request) {
        return ApiResponse.success(service.create(request), "Staff member added");
    }

    @PutMapping("/owner/staff-members/{id}")
    @PreAuthorize(OWNER)
    @Operation(summary = "Edit a staff member", description = "The branch cannot change. Salary changes apply to every month's summary." + GATE)
    public ApiResponse<StaffMemberDto> update(@PathVariable Long id, @Valid @RequestBody StaffMemberRequest request) {
        return ApiResponse.success(service.update(id, request), "Staff member updated");
    }

    @PostMapping("/manage/staff-members/{id}/check-in")
    @PreAuthorize(STAFF)
    @Operation(summary = "Check a staff member in now",
            description = "422 INVALID_STATUS_TRANSITION when today is already recorded or the record is inactive. A Branch Admin cannot "
                    + "check themselves in (403)." + GATE)
    public ApiResponse<StaffDayDto> checkIn(@PathVariable Long id) {
        return ApiResponse.success(service.checkIn(id), "Checked in");
    }

    @PostMapping("/manage/staff-members/{id}/check-out")
    @PreAuthorize(STAFF)
    @Operation(summary = "Check a staff member out now", description = "422 INVALID_STATUS_TRANSITION without an open check-in today." + GATE)
    public ApiResponse<StaffDayDto> checkOut(@PathVariable Long id) {
        return ApiResponse.success(service.checkOut(id), "Checked out");
    }

    @PutMapping("/manage/staff-members/{id}/days/{date}")
    @PreAuthorize(STAFF)
    @Operation(summary = "Record a day",
            description = "PRESENT or HALF_DAY with optional check-in/out times (gym time zone), or PAID_LEAVE / UNPAID_LEAVE. Not in the "
                    + "future; back to the first day of last month." + GATE)
    public ApiResponse<StaffDayDto> setDay(@PathVariable Long id, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                           @Valid @RequestBody StaffDayRequest request) {
        return ApiResponse.success(service.setDay(id, date, request), "Day saved");
    }

    @DeleteMapping("/manage/staff-members/{id}/days/{date}")
    @PreAuthorize(STAFF)
    @Operation(summary = "Clear a day", description = "Same date limits as recording a day." + GATE)
    public ApiResponse<Void> clearDay(@PathVariable Long id, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        service.clearDay(id, date);
        return ApiResponse.success(null, "Day cleared");
    }

    @GetMapping("/manage/staff-members/{id}/days")
    @PreAuthorize(STAFF)
    @Operation(summary = "A staff member's month",
            description = "month as YYYY-MM (default this month): recorded days and the month summary (salary only for the Gym Owner)." + GATE)
    public ApiResponse<StaffMonthDto> month(@PathVariable Long id,
                                            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return ApiResponse.success(service.month(id, month));
    }

    @GetMapping("/owner/staff-payroll")
    @PreAuthorize(OWNER)
    @Operation(summary = "Monthly payroll summary",
            description = "month as YYYY-MM (default this month): per staff member days present, half days, leave, weekly offs, not marked, "
                    + "hours and salary due (pro-rata, D53); totals." + GATE)
    public ApiResponse<PayrollDto> payroll(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                                           @RequestParam(required = false) Long branchId) {
        return ApiResponse.success(service.payroll(month, branchId));
    }

    @GetMapping("/owner/staff-payroll/export")
    @PreAuthorize(OWNER)
    @Operation(summary = "Download the payroll summary (XLSX)",
            description = "Same rows as the summary with a total row; the file name comes in Content-Disposition. Audited "
                    + "(STAFF_PAYROLL_EXPORTED)." + GATE)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The payroll file",
            content = @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary")))
    public void export(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                       @RequestParam(required = false) Long branchId, HttpServletResponse response) throws IOException {
        StaffAttendanceService.PayrollExport export = service.prepareExport(month, branchId);
        response.setContentType(XLSX);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(export.fileName()).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        service.writeExport(export, response.getOutputStream());
        response.flushBuffer();
    }
}
