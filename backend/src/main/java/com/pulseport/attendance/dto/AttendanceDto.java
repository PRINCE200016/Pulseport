package com.pulseport.attendance.dto;

import java.time.Instant;

/** One visit. checkOutAt is null while the member is still in. */
public record AttendanceDto(Long id, Long memberId, String memberCode, String memberName, Long branchId, String branchName,
                            Instant checkInAt, Instant checkOutAt) {}
