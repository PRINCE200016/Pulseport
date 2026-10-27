package com.pulseport.membership;

import com.pulseport.auth.User;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.member.ScopedMembers;
import com.pulseport.membership.dto.AssignMembershipRequest;
import com.pulseport.membership.dto.MembershipDto;
import com.pulseport.membership.dto.RenewSameRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * "Renew same plan" in one call (Round 1 #9, D66): the plan of the member's latest non-cancelled
 * membership, starting the day after the paid-up coverage ends (or today if it lapsed), at the plan's
 * current price unless an amount is given. The renewal goes through {@link MembershipService#assign},
 * so the assign rules, scope and audit row (MEMBERSHIP_ASSIGNED) are the same as for any renewal; the
 * preview applies the same checks and dates without saving.
 */
@Service
@RequiredArgsConstructor
public class MembershipRenewalService {

    private final ScopedMembers scopedMembers;
    private final MemberMembershipRepository memberMembershipRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final MembershipPlanService membershipPlanService;
    private final MembershipService membershipService;

    /** What renew-same would do now: plan, price and dates. Same errors as the renewal itself. */
    @Schema(name = "RenewSamePreviewDto")
    public record Preview(Long planId, String planName, BigDecimal price, LocalDate startDate, LocalDate endDate) {}

    @Transactional(readOnly = true)
    public Preview preview(Long memberId) {
        User member = requireActiveMember(memberId);
        MembershipPlan plan = renewablePlan(memberId);
        membershipPlanService.requireAssignable(plan.getId(), member.getBranchId());
        LocalDate start = membershipService.defaultStart(memberId, membershipService.today());
        return new Preview(plan.getId(), plan.getName(), plan.getPrice(), start, start.plusDays(plan.getDurationDays() - 1L));
    }

    @Transactional
    public MembershipDto renewSame(Long memberId, RenewSameRequest request) {
        requireActiveMember(memberId);
        MembershipPlan plan = renewablePlan(memberId);
        RenewSameRequest body = request == null ? new RenewSameRequest(null, null, null) : request;
        return membershipService.assign(memberId, new AssignMembershipRequest(plan.getId(), null,
                body.amount() != null ? body.amount() : plan.getPrice(), body.notes(), body.paymentMode()));
    }

    /** In the caller's scope (else 404) and ACTIVE (else 422, as assign). */
    private User requireActiveMember(Long memberId) {
        User member = scopedMembers.require(memberId);
        if (!"ACTIVE".equalsIgnoreCase(member.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Memberships can only be assigned to ACTIVE members (this member is " + member.getStatus() + ")");
        }
        return member;
    }

    /** The plan of the latest non-cancelled membership, if the gym still offers it. */
    private MembershipPlan renewablePlan(Long memberId) {
        MemberMembership last = memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId).stream()
                .filter(m -> m.getStatus() != MembershipStatus.CANCELLED)
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                        "No earlier membership to renew; choose a plan"));
        MembershipPlan plan = membershipPlanRepository.findById(last.getPlanId())
                .filter(p -> Objects.equals(p.getGymId(), last.getGymId()))
                .orElse(null);
        if (plan == null || !Boolean.TRUE.equals(plan.getActive())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "The plan " + (plan == null ? "" : plan.getName()) + " is no longer offered; choose a plan");
        }
        return plan;
    }
}
