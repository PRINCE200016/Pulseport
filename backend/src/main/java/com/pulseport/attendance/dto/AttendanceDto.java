package com.pulseport.attendance.dto;

import com.pulseport.attendance.AttendanceMethod;

import java.time.Instant;

/**
 * One visit. checkOutAt is null while the member is still in. memberPhone (M7.13) is filled for staff
 * and null in the member's own responses.
 */
public record AttendanceDto(Long id, Long memberId, String memberCode, String memberName, String memberPhone, Long branchId,
                            String branchName, Instant checkInAt, Instant checkOutAt, AttendanceMethod method) {}
