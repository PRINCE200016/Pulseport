package com.pulseport.member.dto;

import java.util.List;

/**
 * Other members of the gym with the same phone (D68), as far as the caller may see them: a Gym Owner
 * sees all; a Branch Admin sees those of their branch, and only {@code inOtherBranch} for the rest.
 * The data of a 409 PHONE_IN_USE, and the phoneMatch of a pending registration.
 */
public record PhoneMatchDto(List<Member> members, boolean inOtherBranch) {

    public record Member(Long id, String memberCode, String fullName, Long branchId, String status) {}
}
