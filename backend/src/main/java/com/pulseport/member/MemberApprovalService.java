package com.pulseport.member;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.CodeGenerator;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.SortGuard;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.dto.ApproveMemberRequest;
import com.pulseport.member.dto.MemberDecisionDto;
import com.pulseport.member.dto.PendingMemberDto;
import com.pulseport.member.dto.PhoneMatchDto;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanService;
import com.pulseport.membership.MembershipStatus;
import com.pulseport.membership.ReceiptNumbers;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pending member registrations (BR-03, BR-07). The Gym Owner sees every branch of the gym, a Branch
 * Admin only their own branch (Hibernate filters for the list, {@link TenantGuard} for a single
 * member; out of scope is 404).
 * <ul>
 *   <li>Approve: issues the member code (D16), activates the account and creates the first
 *       membership from an assignable plan; max_members of the gym's plan is checked with the gym
 *       row locked. The member is emailed after commit.</li>
 *   <li>Reject: the reason is stored and shown to the member at login (ACCOUNT_REJECTED).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class MemberApprovalService {

    static final Set<String> SORTABLE = Set.of("id", "fullName", "createdAt", "branchId");
    static final int MAX_DAYS_BACK = 30;
    static final int MAX_DAYS_AHEAD = 90;

    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;
    private final MembershipPlanService membershipPlanService;
    private final MemberMembershipRepository memberMembershipRepository;
    private final GymPlanLimits gymPlanLimits;
    private final CodeGenerator codeGenerator;
    private final TenantGuard tenantGuard;
    private final AccountStateCache accountStateCache;
    private final ApplicationEventPublisher events;
    private final NotificationService notificationService;
    private final PhoneMatches phoneMatches;
    private final ReceiptNumbers receiptNumbers;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<PendingMemberDto> pending(Long branchId, Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("role"), Role.MEMBER), cb.equal(root.get("status"), "PENDING"));
        if (branchId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("branchId"), branchId));
        }
        Page<User> page = userRepository.findAll(spec, SortGuard.allow(pageable, SORTABLE));
        List<Long> ids = page.getContent().stream().map(User::getId).toList();
        Map<Long, MemberProfile> profiles = memberProfileRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(MemberProfile::getUserId, Function.identity()));
        Map<Long, String> branchNames = branchRepository.findAllById(
                        page.getContent().stream().map(User::getBranchId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
        Map<Long, PhoneMatchDto> phoneMatches = this.phoneMatches.forMembers(TenantContext.getGymId(), page.getContent());
        return PageResponse.from(page, page.getContent().stream().map(u -> {
            MemberProfile profile = profiles.get(u.getId());
            return new PendingMemberDto(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getBranchId(),
                    branchNames.get(u.getBranchId()), profile != null ? profile.getGender() : null,
                    profile != null ? profile.getDateOfBirth() : null, u.getCreatedAt(), phoneMatches.get(u.getId()));
        }).toList());
    }

    @Transactional
    @Audited(action = "MEMBER_APPROVED", targetType = "USER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{memberCode: #result.memberCode(), planId: #request.planId(), amount: #request.amount(), "
                    + "startDate: #result.membership().startDate().toString(), endDate: #result.membership().endDate().toString()}")
    public MemberDecisionDto approve(Long memberId, ApproveMemberRequest request) {
        Gym gym = lockOwnGym();
        User member = scopedPendingMember(memberId);
        Branch branch = branchRepository.findById(member.getBranchId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Branch not found"));
        if (branch.getStatus() != BranchStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "The member's branch is inactive. Reactivate it before approving members.");
        }
        MembershipPlan plan = membershipPlanService.requireAssignable(request.planId(), member.getBranchId());
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone())));
        LocalDate start = request.startDate() != null ? request.startDate() : today;
        if (start.isBefore(today.minusDays(MAX_DAYS_BACK)) || start.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Start date must be within 30 days before and 90 days after today",
                    List.of(new ApiResponse.FieldErrorItem("startDate", "Must be between %s and %s"
                            .formatted(today.minusDays(MAX_DAYS_BACK), today.plusDays(MAX_DAYS_AHEAD)))));
        }
        gymPlanLimits.requireRoomForActiveMember(gym);

        Instant now = Instant.now(clock);
        member.setUserCode(codeGenerator.nextMemberCode(gym.getId(), gym.getGymCode()));
        member.setStatus("ACTIVE");
        member.setApprovedBy(TenantContext.getUserId());
        member.setApprovedAt(now);
        member.setRejectionReason(null);
        User saved = userRepository.save(member);

        ReceiptNumbers.Payment payment = receiptNumbers.record(gym.getId(), request.amount(), request.paymentMode());
        MemberMembership membership = memberMembershipRepository.save(MemberMembership.builder()
                .gymId(gym.getId())
                .branchId(saved.getBranchId())
                .memberId(saved.getId())
                .planId(plan.getId())
                .startDate(start)
                .endDate(start.plusDays(plan.getDurationDays() - 1L))
                .status(MembershipStatus.ACTIVE)
                .amount(request.amount())
                .paymentMode(payment.mode())
                .receiptNo(payment.receiptNo())
                .notes(blankToNull(request.notes()))
                .createdBy(TenantContext.getUserId())
                .createdAt(now)
                .build());
        accountStateCache.evictUser(saved.getId());
        notificationService.notify(saved, NotificationType.MEMBER_APPROVED, "Welcome to " + gym.getName(),
                "Your membership is approved. Member code " + saved.getUserCode() + ", " + plan.getName() + " until "
                        + membership.getEndDate() + ".", "MEMBER_APPROVED:" + saved.getId(), false);
        events.publishEvent(new MemberDecisionEvents.MemberApproved(saved.getId(), membership.getId()));

        return new MemberDecisionDto(saved.getId(), saved.getGymId(), saved.getBranchId(), saved.getFullName(),
                saved.getStatus(), saved.getUserCode(), null,
                new MemberDecisionDto.Membership(membership.getId(), plan.getId(), plan.getName(), membership.getStartDate(),
                        membership.getEndDate(), membership.getStatus(), membership.getAmount()));
    }

    @Transactional
    @Audited(action = "MEMBER_REJECTED", targetType = "USER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{reason: #reason}")
    public MemberDecisionDto reject(Long memberId, String reason) {
        User member = scopedPendingMember(memberId);
        member.setStatus("REJECTED");
        member.setRejectionReason(reason.trim());
        User saved = userRepository.save(member);
        accountStateCache.evictUser(saved.getId());
        String gymName = gymRepository.findById(saved.getGymId()).map(Gym::getName).orElse("your gym");
        notificationService.notify(saved, NotificationType.MEMBER_REJECTED, "Registration not approved",
                "Your registration at " + gymName + " was not approved. Reason: " + saved.getRejectionReason(),
                "MEMBER_REJECTED:" + saved.getId(), false);
        events.publishEvent(new MemberDecisionEvents.MemberRejected(saved.getEmail(), saved.getFullName(), gymName,
                saved.getRejectionReason()));
        return new MemberDecisionDto(saved.getId(), saved.getGymId(), saved.getBranchId(), saved.getFullName(),
                saved.getStatus(), null, saved.getRejectionReason(), null);
    }

    /** A PENDING member in the caller's scope; another gym's or branch's member is 404. */
    private User scopedPendingMember(Long memberId) {
        User member = userRepository.findById(memberId).orElse(null);
        if (member == null || member.getRole() != Role.MEMBER) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Member not found");
        }
        tenantGuard.checkBranchScope(member.getGymId(), member.getBranchId());
        if (!"PENDING".equalsIgnoreCase(member.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Registration is already " + member.getStatus());
        }
        return member;
    }

    private Gym lockOwnGym() {
        Long gymId = TenantContext.getGymId();
        return (gymId == null ? Optional.<Gym>empty() : gymRepository.findByIdForUpdate(gymId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
