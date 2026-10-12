package com.pulseport.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /manage/attendance/check-in. branchId is required for the Gym Owner; a Branch Admin
 * always checks in at their own branch.
 */
public record CheckInRequest(
        @NotBlank(message = "memberCode is required") @Size(max = 20, message = "memberCode is at most 20 characters") String memberCode,
        Long branchId) {}
