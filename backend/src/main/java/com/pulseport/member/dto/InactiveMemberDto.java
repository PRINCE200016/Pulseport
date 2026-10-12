package com.pulseport.member.dto;

import java.time.LocalDate;

/** A member with no activity (log or check-in) for a while; lastActiveDate falls back to the approval date. */
public record InactiveMemberDto(Long id, String memberCode, String fullName, String phone, String email, Long branchId,
                                String branchName, LocalDate lastActiveDate, long daysInactive) {}
