package com.pulseport.membership;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.ScopedMembers;
import com.pulseport.membership.dto.AssignMembershipRequest;
import com.pulseport.membership.dto.MembershipDto;
import com.pulseport.membership.dto.RenewalDueDto;
import com.pulseport.referral.ReferralService;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Memberships of a member (offline payments, spec 4.3): history, assign or renew, cancel, and the
 * renewals-due list. Staff scope comes from {@link ScopedMembers}; lists rely on the tenant filters.
 * "Today" is the date in the caller's gym timezone.
 */
@Service
@RequiredArgsConstructor
public class MembershipService {

    static final int MAX_DAYS_BACK = 30;
    static final int MAX_DAYS_AHEAD = 400;

    private final MemberMembershipRepository memberMembershipRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final MembershipPlanService membershipPlanService;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final ScopedMembers scopedMembers;
    private final ReferralService referralService;
    private final ReceiptNumbers receiptNumbers;
    private final Clock clock;

    /** Today in the caller's gym timezone. */
    public LocalDate today() {
        Long gymId = TenantContext.getGymId();
        String zone = gymId == null ? "Asia/Kolkata"
                : gymRepository.findById(gymId).map(Gym::getTimezone).orElse("Asia/Kolkata");
        return LocalDate.now(clock.withZone(ZoneId.of(zone)));
    }

    @Transactional(readOnly = true)
    public List<MembershipDto> history(Long memberId) {
        scopedMembers.require(memberId);
        List<MemberMembership> memberships = memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId);
        Map<Long, String> planNames = planNames(memberships.stream().map(MemberMembership::getPlanId).toList());
        LocalDate today = today();
        return memberships.stream().map(m -> toDto(m, planNames.get(m.getPlanId()), today)).toList();
    }

    /** ACTIVE memberships of the given members, grouped by member id, for coverage calculations. */
    @Transactional(readOnly = true)
    public Map<Long, List<MemberMembership>> activeMemberships(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return memberMembershipRepository.findByMemberIdInAndStatus(memberIds, MembershipStatus.ACTIVE).stream()
                .collect(Collectors.groupingBy(MemberMembership::getMemberId));
    }

    @Transactional
    @Audited(action = "MEMBERSHIP_ASSIGNED", targetType = "MEMBERSHIP", targetId = "#result.id()", gymId = "#result.gymId()",
            details = "{memberId: #memberId, planId: #request.planId(), startDate: #result.startDate().toString(), "
                    + "endDate: #result.endDate().toString(), amount: #request.amount(), paymentMode: #result.paymentMode(), "
                    + "receiptNo: #result.receiptNo()}")
    public MembershipDto assign(Long memberId, AssignMembershipRequest request) {
        User member = scopedMembers.require(memberId);
        if (!"ACTIVE".equalsIgnoreCase(member.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Memberships can only be assigned to ACTIVE members (this member is " + member.getStatus() + ")");
        }
        MembershipPlan plan = membershipPlanService.requireAssignable(request.planId(), member.getBranchId());
        LocalDate today = today();
        LocalDate start = request.startDate() != null ? request.startDate() : defaultStart(memberId, today);
        if (start.isBefore(today.minusDays(MAX_DAYS_BACK)) || start.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw fieldError("startDate", "Start date must be within 30 days before and 400 days after today");
        }
        LocalDate end = start.plusDays(plan.getDurationDays() - 1L);
        List<MemberMembership> overlapping = memberMembershipRepository.findOverlapping(memberId, MembershipStatus.ACTIVE, start, end);
        if (!overlapping.isEmpty()) {
            LocalDate lastEnd = overlapping.stream().map(MemberMembership::getEndDate).max(LocalDate::compareTo).orElseThrow();
            throw fieldError("startDate", "Overlaps an active membership ending " + lastEnd + "; start on " + lastEnd.plusDays(1)
                    + " or later");
        }
        ReceiptNumbers.Payment payment = receiptNumbers.record(member.getGymId(), request.amount(), request.paymentMode());
        MemberMembership saved = memberMembershipRepository.save(MemberMembership.builder()
                .gymId(member.getGymId())
                .branchId(member.getBranchId())
                .memberId(memberId)
                .planId(plan.getId())
                .startDate(start)
                .endDate(end)
                .status(MembershipStatus.ACTIVE)
                .amount(request.amount())
                .paymentMode(payment.mode())
                .receiptNo(payment.receiptNo())
                .notes(blankToNull(request.notes()))
                .createdBy(TenantContext.getUserId())
                .createdAt(Instant.now(clock))
                .build());
        // Referral days earned while the member had no membership go on this one (M7.8)
        referralService.applyEarned(memberId);
        return toDto(saved, plan.getName(), today);
    }

    /** Where a renewal starts by default: the day after the paid-up coverage ends, or today if it lapsed. */
    public LocalDate defaultStart(Long memberId, LocalDate today) {
        return memberMembershipRepository.findLastEndDate(memberId, MembershipStatus.ACTIVE)
                .filter(end -> !end.isBefore(today)).map(end -> end.plusDays(1)).orElse(today);
    }

    @Transactional
    @Audited(action = "MEMBERSHIP_CANCELLED", targetType = "MEMBERSHIP", targetId = "#id", gymId = "#result.gymId()",
            details = "{memberId: #result.memberId(), reason: #reason}")
    public MembershipDto cancel(Long id, String reason) {
        MemberMembership membership = memberMembershipRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Membership not found"));
        // Scope follows the member, so out-of-scope memberships are 404 as well
        scopedMembers.require(membership.getMemberId());
        if (membership.getStatus() != MembershipStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Membership is already " + membership.getStatus());
        }
        membership.setStatus(MembershipStatus.CANCELLED);
        membership.setCancelledBy(TenantContext.getUserId());
        membership.setCancelledAt(Instant.now(clock));
        membership.setCancelReason(reason.trim());
        MemberMembership saved = memberMembershipRepository.save(membership);
        String planName = membershipPlanRepository.findById(saved.getPlanId()).map(MembershipPlan::getName).orElse(null);
        return toDto(saved, planName, today());
    }

    /**
     * Members whose paid-up coverage ends within {@code days} (1 to 90) and who have not renewed,
     * soonest first. Branch Admins always get their own branch (tenant filter).
     */
    @Transactional(readOnly = true)
    public PageResponse<RenewalDueDto> renewalsDue(int days, Long branchId, Pageable pageable) {
        if (days < 1 || days > 90) {
            throw fieldError("days", "days must be between 1 and 90");
        }
        LocalDate today = today();
        return renewalsDue(today, today.plusDays(days), branchId, pageable);
    }

    /** The renewals-due rule (D30) for any window [from, to], soonest first; used by the reports (M6.1). */
    @Transactional(readOnly = true)
    public PageResponse<RenewalDueDto> renewalsDue(LocalDate from, LocalDate to, Long branchId, Pageable pageable) {
        LocalDate today = today();
        Pageable byEndDate = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by("endDate").ascending().and(Sort.by("id")));
        Page<MemberMembership> page = memberMembershipRepository.findRenewalsDue(from, to, branchId, byEndDate);
        List<MemberMembership> rows = page.getContent();
        Map<Long, User> members = userRepository.findAllById(rows.stream().map(MemberMembership::getMemberId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, String> planNames = planNames(rows.stream().map(MemberMembership::getPlanId).toList());
        Map<Long, String> branchNames = branchRepository.findAllById(members.values().stream().map(User::getBranchId)
                        .filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
        return PageResponse.from(page, rows.stream().map(m -> {
            User u = members.get(m.getMemberId());
            Long memberBranch = u != null ? u.getBranchId() : m.getBranchId();
            return new RenewalDueDto(m.getMemberId(), u != null ? u.getUserCode() : null, u != null ? u.getFullName() : null,
                    u != null ? u.getPhone() : null, memberBranch, branchNames.get(memberBranch), m.getId(),
                    planNames.get(m.getPlanId()), m.getEndDate(), ChronoUnit.DAYS.between(today, m.getEndDate()));
        }).toList());
    }

    public MembershipDto toDto(MemberMembership m, String planName, LocalDate today) {
        boolean active = m.getStatus() == MembershipStatus.ACTIVE;
        boolean current = active && !m.getStartDate().isAfter(today) && !m.getEndDate().isBefore(today);
        Long daysLeft = active ? ChronoUnit.DAYS.between(today, m.getEndDate()) : null;
        return new MembershipDto(m.getId(), m.getGymId(), m.getMemberId(), m.getBranchId(), m.getPlanId(), planName, m.getStartDate(),
                m.getEndDate(), m.getStatus(), current, daysLeft, m.getAmount(), m.getNotes(), m.getCreatedBy(),
                m.getCreatedAt(), m.getCancelledAt(), m.getCancelReason(), m.getPaymentMode(), m.getReceiptNo());
    }

    public Map<Long, String> planNames(Collection<Long> planIds) {
        return membershipPlanRepository.findAllById(planIds.stream().filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(MembershipPlan::getId, MembershipPlan::getName));
    }

    /** The plan behind a membership, for its description and benefits (D47); null if it is gone. */
    @Transactional(readOnly = true)
    public MembershipPlan plan(Long planId) {
        return planId == null ? null : membershipPlanRepository.findById(planId).orElse(null);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static BusinessException fieldError(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
