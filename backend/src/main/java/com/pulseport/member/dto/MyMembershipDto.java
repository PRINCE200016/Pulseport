package com.pulseport.member.dto;

import com.pulseport.membership.MembershipState;
import com.pulseport.membership.dto.MembershipDto;

import java.time.LocalDate;
import java.util.List;

/**
 * The member's own coverage: state today, the current and next membership, and the history, plus
 * what the current plan includes (D47; empty when there is no current plan).
 */
public record MyMembershipDto(MembershipState state, LocalDate paidUntil, Long daysLeft, MembershipDto current,
                              MembershipDto upcoming, List<MembershipDto> history, String planDescription,
                              List<String> planBenefits, LocalDate frozenFrom, LocalDate frozenUntil) {}
