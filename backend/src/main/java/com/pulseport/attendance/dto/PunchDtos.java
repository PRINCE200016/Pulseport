package com.pulseport.attendance.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

/** Member punch in/out and the staff attendance KPIs (M7.13, D60). */
public final class PunchDtos {

    private PunchDtos() {}

    /** Why the member cannot punch in now, checked in this order. DONE_TODAY: one visit a day (D62). */
    public enum PunchBlockReason { FEATURE_OFF, ATTENDANCE_OFF, NO_MEMBERSHIP, FROZEN, DONE_TODAY }

    /**
     * GET /me/attendance/current. visit is the open visit (no check-out, within autoOutMinutes) or
     * null; todayVisit is today's latest visit when none is open (it ended, or ran past the auto-out
     * time), else null; punchInAllowed is true when nothing blocks punching in and no visit is open.
     * geofenceRequired: punch-in must send the device location (D69); ask for it only then.
     */
    @Schema(name = "MemberPunchStateDto")
    public record MemberPunchState(AttendanceDto visit, AttendanceDto todayVisit, boolean punchInAllowed, PunchBlockReason reason,
                                   int autoOutMinutes, boolean geofenceRequired) {}

    /**
     * Body of POST /me/attendance/punch-in (D69), optional. Needed only when geofenceRequired: the
     * device location and its accuracy in metres. Checked against the branch at punch time and never
     * stored, audited or logged.
     */
    @Schema(name = "PunchInRequest")
    public record PunchInRequest(
            @DecimalMin(value = "-90", message = "Invalid location") @DecimalMax(value = "90", message = "Invalid location") Double latitude,
            @DecimalMin(value = "-180", message = "Invalid location") @DecimalMax(value = "180", message = "Invalid location") Double longitude,
            @PositiveOrZero(message = "Invalid location accuracy") Double accuracyM) {}

    /**
     * GET /manage/attendance/summary for one day in the gym's time zone. activeMembers: ACTIVE members
     * with an ACTIVE membership covering today that is not frozen today; notYetToday and
     * notComing7Days count among them. cameToday: distinct members checked in today. insideNow: open
     * visits (no check-out, checked in less than 180 minutes ago).
     */
    @Schema(name = "AttendanceSummaryDto")
    public record AttendanceSummary(LocalDate date, long activeMembers, long cameToday, long insideNow, long notYetToday,
                                    long notComing7Days) {}

    /**
     * GET /manage/attendance/not-coming row. lastVisit is a date in the gym's time zone; both are null if never visited.
     * uiLanguage (en or hi) picks the WhatsApp nudge language (D77: the NOT_COMING WhatsApp list has the message ready).
     */
    @Schema(name = "NotComingMemberDto")
    public record NotComingMember(Long memberId, String memberCode, String fullName, String phone, Long branchId, String branchName,
                                  LocalDate lastVisit, Long daysSince, String uiLanguage) {}
}
