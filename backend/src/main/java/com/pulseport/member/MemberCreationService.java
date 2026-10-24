package com.pulseport.member;

import com.pulseport.audit.Audited;
import com.pulseport.auth.SetPasswordService;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.CodeGenerator;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.dto.CreateMemberRequest;
import com.pulseport.member.dto.MemberDetailDto;
import com.pulseport.member.importing.MemberImportEvents;
import com.pulseport.membership.MembershipService;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Members created by staff, one at a time (manual add) or from a spreadsheet (bulk import, D31).
 * Such members are ACTIVE at once with a member code, have no usable password and get a single-use
 * set-password link by email after commit; health-data consent is given later by the member (D17).
 */
@Service
@RequiredArgsConstructor
public class MemberCreationService {

    /** Stored instead of a password hash: never matches, so the member must use the set-password link. */
    public static final String NO_PASSWORD = "!imported-no-password";

    private final GymRepository gymRepository;
    private final BranchService branchService;
    private final GymPlanLimits gymPlanLimits;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final CodeGenerator codeGenerator;
    private final SetPasswordService setPasswordService;
    private final MembershipService membershipService;
    private final MemberManagementService memberManagementService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * Adds one member. Same rules as the import: email unique across PulsePort, phone unique among the
     * gym's members, the gym's member limit (checked with the gym row locked), an active branch in the
     * caller's scope. The first membership (required for staff adds, D65) follows the assign rules, in the
     * same transaction: an invalid plan adds nothing.
     */
    @Transactional
    @Audited(action = "MEMBER_CREATED", targetType = "USER", targetId = "#result.id()", gymId = "#result.gymId()",
            details = "{memberCode: #result.memberCode(), branchId: #result.branchId(), "
                    + "planId: #request.membership().planId(), amount: #request.membership().amount()}")
    public MemberDetailDto create(CreateMemberRequest request) {
        Long branchId = request.branchId();
        if (TenantContext.getRole() == Role.BRANCH_ADMIN && branchId == null) {
            branchId = TenantContext.getBranchId();
        }
        if (branchId == null) {
            throw fieldError(ErrorCode.VALIDATION_ERROR, "branchId", "Choose a branch");
        }
        Gym gym = Optional.ofNullable(TenantContext.getGymId()).flatMap(gymRepository::findByIdForUpdate)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        Branch branch = branchService.scopedBranch(branchId);
        if (branch.getStatus() != BranchStatus.ACTIVE) {
            throw fieldError(ErrorCode.VALIDATION_ERROR, "branchId", "Choose an active branch");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }
        if (!userRepository.findMemberPhonesOfGym(gym.getId(), List.of(request.phone())).isEmpty()) {
            throw fieldError(ErrorCode.DUPLICATE, "phone", "Phone already belongs to a member of this gym");
        }
        gymPlanLimits.requireRoomForActiveMember(gym);

        User member;
        try {
            member = createActive(gym, branch, request.fullName().trim(), email, request.phone(), request.gender(),
                    request.dateOfBirth(), Instant.now(clock));
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // A concurrent registration with the same email passed the existence check.
            throw duplicateEmail();
        }
        membershipService.assign(member.getId(), request.membership());
        events.publishEvent(new MemberImportEvents.MembersImported(gym.getName(), List.of(invite(member))));
        return memberManagementService.get(member.getId());
    }

    /** Saves an ACTIVE member with a member code and a profile without consent. */
    public User createActive(Gym gym, Branch branch, String fullName, String email, String phone, Gender gender,
                             LocalDate dateOfBirth, Instant now) {
        User member = userRepository.save(User.builder()
                .role(Role.MEMBER)
                .gymId(gym.getId())
                .branchId(branch.getId())
                .userCode(codeGenerator.nextMemberCode(gym.getId(), gym.getGymCode()))
                .fullName(fullName)
                .email(email)
                .phone(phone)
                .passwordHash(NO_PASSWORD)
                .status("ACTIVE")
                .approvedBy(TenantContext.getUserId())
                .approvedAt(now)
                .createdAt(now)
                .build());
        memberProfileRepository.save(MemberProfile.builder()
                .userId(member.getId()).gymId(gym.getId()).branchId(branch.getId())
                .gender(gender).dateOfBirth(dateOfBirth).createdAt(now).build());
        return member;
    }

    /** A set-password link for the member, emailed after commit. */
    public MemberImportEvents.Invite invite(User member) {
        return new MemberImportEvents.Invite(member.getEmail(), member.getFullName(), member.getUserCode(),
                setPasswordService.issue(member.getId()));
    }

    private static BusinessException duplicateEmail() {
        return fieldError(ErrorCode.DUPLICATE, "email", "Email is already registered");
    }

    private static BusinessException fieldError(ErrorCode code, String field, String message) {
        return new BusinessException(code, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
