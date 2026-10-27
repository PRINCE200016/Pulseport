package com.pulseport.registration.dto;

import com.pulseport.branding.dto.PublicGymPageDto;

/**
 * The welcome page a branch QR opens (GET /public/join/{token}): gym and branch, and the gym's own
 * page (W1) shown above the join form.
 *
 * @param acceptingRegistrations false when the branch is inactive or the gym's service is paused;
 *                               the form should then not be shown
 * @param unavailableReason      BRANCH_INACTIVE or GYM_UNAVAILABLE when not accepting, else null
 * @param page                   the gym's welcome page; null while not accepting, so a paused gym is
 *                               never advertised
 */
public record JoinInfoResponse(String gymName, String branchName, String branchCity,
                               boolean acceptingRegistrations, String unavailableReason, PublicGymPageDto page,
                               boolean acceptingEnquiries) {}
