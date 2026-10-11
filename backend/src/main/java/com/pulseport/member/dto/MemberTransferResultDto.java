package com.pulseport.member.dto;

import com.pulseport.membership.AccessType;

/**
 * Result of a transfer. currentPlanName / currentPlanAccessType describe the membership covering
 * today (null if none). newPlanRequired is true when an ACTIVE membership that has not ended is a
 * SINGLE_BRANCH plan of another branch: the UI then prompts the owner to assign a plan for the new
 * branch (spec 4.7 step 4). ALL_BRANCHES plans keep covering the member.
 */
public record MemberTransferResultDto(MemberTransferDto transfer, String currentPlanName,
                                      AccessType currentPlanAccessType, boolean newPlanRequired) {}
