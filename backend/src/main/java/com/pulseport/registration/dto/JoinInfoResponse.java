package com.pulseport.registration.dto;

/**
 * Header of the member join page opened from a branch QR (GET /public/join/{token}).
 *
 * @param acceptingRegistrations false when the branch is inactive or the gym's service is paused;
 *                               the form should then not be shown
 * @param unavailableReason      BRANCH_INACTIVE or GYM_UNAVAILABLE when not accepting, else null
 */
public record JoinInfoResponse(String gymName, String branchName, String branchCity,
                               boolean acceptingRegistrations, String unavailableReason) {}
