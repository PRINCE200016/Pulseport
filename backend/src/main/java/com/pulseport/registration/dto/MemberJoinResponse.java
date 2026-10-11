package com.pulseport.registration.dto;

/** Result of a member registration: the account waits for approval by the branch (BR-03, BR-05). */
public record MemberJoinResponse(Long memberId, String status, String gymName, String branchName) {}
