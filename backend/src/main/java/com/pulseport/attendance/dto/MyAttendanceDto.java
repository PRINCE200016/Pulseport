package com.pulseport.attendance.dto;

import com.pulseport.common.PageResponse;

/** GET /me/attendance: whether the member's branch records attendance, and their visits (newest first). */
public record MyAttendanceDto(boolean attendanceEnabled, PageResponse<AttendanceDto> visits) {}
