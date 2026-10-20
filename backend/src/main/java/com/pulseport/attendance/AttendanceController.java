package com.pulseport.attendance;

import com.pulseport.attendance.dto.AttendanceDto;
import com.pulseport.attendance.dto.CheckInRequest;
import com.pulseport.attendance.dto.MyAttendanceDto;
import com.pulseport.attendance.dto.SelfCheckInDtos;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Attendance", description = "Optional check-in / check-out, only for branches with attendance enabled (BR-13)")
public class AttendanceController {

    private final AttendanceService attendanceService;

    @PostMapping("/manage/attendance/check-in")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Check a member in by member code",
            description = "Branch Admin: at their own branch (another branchId is 404), members of that branch. Gym Owner: branchId required, any member "
                    + "of the gym. 403 FORBIDDEN when the branch has attendance switched off; 404 for an unknown or out-of-scope "
                    + "code; 422 INVALID_STATUS_TRANSITION for an inactive member; 409 DUPLICATE when already checked in today.")
    public ApiResponse<AttendanceDto> checkIn(@Valid @RequestBody CheckInRequest request) {
        return ApiResponse.success(attendanceService.checkIn(request).attendance(), "Checked in");
    }

    @PatchMapping("/manage/attendance/{id}/check-out")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Check a visit out",
            description = "404 outside the caller's scope; 403 FORBIDDEN when attendance is off; 422 INVALID_STATUS_TRANSITION "
                    + "when already checked out.")
    public ApiResponse<AttendanceDto> checkOut(@PathVariable Long id) {
        return ApiResponse.success(attendanceService.checkOut(id).attendance(), "Checked out");
    }

    @PostMapping("/me/check-in")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Check myself in with the branch check-in QR",
            description = "Member scans the branch check-in QR (M7.3). 404 for a code of another gym; 403 FORBIDDEN when the branch "
                    + "does not record visits, the membership is not current, or it is for another branch; 403 "
                    + "FEATURE_NOT_IN_PLAN without SELF_CHECK_IN. Once a day per branch: a repeat scan returns alreadyCheckedIn.")
    public ApiResponse<SelfCheckInDtos.Result> selfCheckIn(@Valid @RequestBody SelfCheckInDtos.Request request) {
        SelfCheckInDtos.Result result = attendanceService.selfCheckIn(request.token());
        return ApiResponse.success(result, result.alreadyCheckedIn() ? "Already checked in today" : "Checked in");
    }

    @GetMapping("/manage/attendance/at-risk")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Members at risk of leaving",
            description = "Active members with a current membership who visited before but not in the last `days` (7-60, default "
                    + "14), quietest first, at most 200. Branch Admin: own branch. Needs SELF_CHECK_IN (else 403 FEATURE_NOT_IN_PLAN).")
    public ApiResponse<List<SelfCheckInDtos.AtRiskMember>> atRisk(@RequestParam(required = false) Integer days,
                                                                  @RequestParam(required = false) Long branchId) {
        return ApiResponse.success(attendanceService.atRisk(days, branchId));
    }

    @GetMapping("/manage/attendance")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Attendance for a date",
            description = "Visits checked in on the date (default today, gym timezone), newest first. Branch Admin: own branch. "
                    + "Gym Owner: branchId, or every branch when omitted. 403 FORBIDDEN for a branch with attendance off.")
    public ApiResponse<PageResponse<AttendanceDto>> forDate(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long branchId,
            @PageableDefault(size = 50) Pageable pageable) {
        return ApiResponse.success(attendanceService.forDate(date, branchId, pageable));
    }

    @GetMapping("/me/attendance")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My attendance",
            description = "Own visits, newest first, and attendanceEnabled for the member's branch (the UI hides attendance "
                    + "when it is off and there are no visits).")
    public ApiResponse<MyAttendanceDto> mine(@PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(attendanceService.mine(pageable));
    }
}
