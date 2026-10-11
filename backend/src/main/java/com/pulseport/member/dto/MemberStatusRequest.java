package com.pulseport.member.dto;

import jakarta.validation.constraints.NotNull;

/** Body of PATCH /manage/members/{id}/status. Only approved members can be activated or deactivated. */
public record MemberStatusRequest(@NotNull(message = "Status is required") Status status) {

    public enum Status { ACTIVE, INACTIVE }
}
