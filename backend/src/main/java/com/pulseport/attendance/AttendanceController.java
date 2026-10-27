package com.pulseport.attendance;

import com.pulseport.attendance.dto.AttendanceDto;
import com.pulseport.attendance.dto.CheckInRequest;
import com.pulseport.attendance.dto.MyAttendanceDto;
import com.pulseport.attendance.dto.PunchDtos;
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
                    + "code; 422 INVALID_STATUS_TRANSITION for an inactive or frozen member; 409 DUPLICATE while the member has an open visit "
                    + "(no check-out, checked in less than 180 minutes ago, M7.13).")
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
                    + "FEATURE_NOT_IN_PLAN without SELF_CHECK_IN. One visit a day (D62): while a visit is open, or after today's "
                    + "visit ended, a scan returns that visit with alreadyCheckedIn and records nothing new.")
    public ApiResponse<SelfCheckInDtos.Result> selfCheckIn(@Valid @RequestBody SelfCheckInDtos.Request request) {
        SelfCheckInDtos.Result result = attendanceService.selfCheckIn(request.token());
        return ApiResponse.success(result, result.alreadyCheckedIn() ? "Already checked in today" : "Checked in");
    }

    @GetMapping("/me/attendance/current")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My punch state",
            description = "M7.13: the open visit (no check-out, checked in less than autoOutMinutes ago) or null; todayVisit, today's "
                    + "finished visit when none is open (D62); punchInAllowed; and reason when punching in is not possible: FEATURE_OFF, "
                    + "ATTENDANCE_OFF, NO_MEMBERSHIP, FROZEN or DONE_TODAY (checked in that order).")
    public ApiResponse<PunchDtos.MemberPunchState> current() {
        return ApiResponse.success(attendanceService.current());
    }

    @PostMapping("/me/attendance/punch-in")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Punch in",
            description = "M7.13: a visit at the member's current branch with method APP. 403 FEATURE_NOT_IN_PLAN without SELF_CHECK_IN; "
                    + "403 FORBIDDEN when the branch does not record visits or the membership is not current; 422 "
                    + "INVALID_STATUS_TRANSITION when frozen, while a visit is open (\"You are already punched in\") or once the member has "
                    + "visited today at any branch (\"You have already visited today\", D62: one visit a day). D69: when the branch has "
                    + "a punch-in area (geofenceRequired in /me/attendance/current), send {latitude, longitude, accuracyM}: 422 "
                    + "LOCATION_REQUIRED without a location or with accuracy worse than 100 m, 422 LOCATION_TOO_FAR outside the radius; "
                    + "the app then offers the QR scan. The location is never stored.")
    public ApiResponse<AttendanceDto> punchIn(@Valid @RequestBody(required = false) PunchDtos.PunchInRequest request) {
        return ApiResponse.success(attendanceService.punchIn(request), "Punched in");
    }

    @PostMapping("/me/attendance/punch-out")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Punch out", description = "M7.13: closes the open visit now. 422 INVALID_STATUS_TRANSITION when none is open.")
    public ApiResponse<AttendanceDto> punchOut() {
        return ApiResponse.success(attendanceService.punchOut(), "Punched out");
    }

    @GetMapping("/manage/attendance/summary")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Attendance KPIs for today",
            description = "M7.13, gym timezone: activeMembers (ACTIVE members with a current, unfrozen membership), cameToday (distinct "
                    + "members checked in today), insideNow (open visits), notYetToday and notComing7Days (among activeMembers, no visit "
                    + "today / in the last 7 days or never). Branch Admin: own branch (another branchId is 404). Gym Owner: branchId, "
                    + "or the whole gym when omitted.")
    public ApiResponse<PunchDtos.AttendanceSummary> summary(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(attendanceService.summary(branchId));
    }

    @GetMapping("/manage/attendance/inside")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Members inside now",
            description = "M7.13: open visits (no check-out, checked in less than 180 minutes ago), newest first, with the member's "
                    + "phone; check out with PATCH /manage/attendance/{id}/check-out. Scope as for /summary.")
    public ApiResponse<List<AttendanceDto>> inside(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(attendanceService.inside(branchId));
    }

    @GetMapping("/manage/attendance/not-coming")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Members not coming",
            description = "M7.13: ACTIVE members with a current, unfrozen membership and no visit in the last days (1-90, default 7, "
                    + "today included) or never: never first, then the longest ago, at most 200. Scope as for /summary.")
    public ApiResponse<List<PunchDtos.NotComingMember>> notComing(@RequestParam(required = false) Integer days,
                                                                 @RequestParam(required = false) Long branchId) {
        return ApiResponse.success(attendanceService.notComing(days, branchId));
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
