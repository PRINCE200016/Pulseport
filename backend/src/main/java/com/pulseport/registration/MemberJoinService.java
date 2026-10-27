package com.pulseport.registration;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.member.MemberDecisionEvents;
import com.pulseport.member.MemberProfile;
import com.pulseport.member.MemberProfileRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.referral.ReferralService;
import com.pulseport.registration.dto.JoinInfoResponse;
import com.pulseport.registration.dto.MemberJoinRequest;
import com.pulseport.registration.dto.MemberJoinResponse;
import com.pulseport.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Member self-registration from a branch QR (spec 4.2, BR-02, BR-03, BR-05). The member account is
 * PENDING until the Branch Admin or Gym Owner approves it; the member code is issued only then
 * (BR-07). Health-data consent is mandatory (D17).
 */
@Service
@RequiredArgsConstructor
public class MemberJoinService {

    /** Gym statuses in which the gym takes new members. GRACE keeps the service running. */
    static final Set<GymStatus> OPEN = EnumSet.of(GymStatus.ACTIVE, GymStatus.GRACE);

    private final BranchRepository branchRepository;
    private final com.pulseport.branding.GymPageService gymPageService;
    private final GymRepository gymRepository;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final ReferralService referralService;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final Clock clock;
    private final com.pulseport.enquiry.OnlineEnquiryService onlineEnquiryService;

    @Transactional(readOnly = true)
    public JoinInfoResponse info(String token) {
        Branch branch = branch(token);
        Gym gym = gymRepository.findById(branch.getGymId()).orElseThrow(MemberJoinService::unknownLink);
        String reason = branch.getStatus() != BranchStatus.ACTIVE ? "BRANCH_INACTIVE"
                : !OPEN.contains(gym.getStatus()) ? "GYM_UNAVAILABLE" : null;
        return new JoinInfoResponse(gym.getName(), branch.getName(), branch.getCity(), reason == null, reason,
                reason == null ? gymPageService.publicPage(gym, branch) : null, onlineEnquiryService.accepting(branch, gym));
    }

    @Transactional
    public MemberJoinResponse join(String token, MemberJoinRequest request) {
        Branch branch = branch(token);
        Gym gym = gymRepository.findById(branch.getGymId()).orElseThrow(MemberJoinService::unknownLink);
        if (branch.getStatus() != BranchStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.BRANCH_INACTIVE, "This branch is not taking registrations. Contact the gym.");
        }
        if (!OPEN.contains(gym.getStatus())) {
            throw new BusinessException(switch (gym.getStatus()) {
                case ON_HOLD -> ErrorCode.GYM_ON_HOLD;
                case BLOCKED -> ErrorCode.GYM_BLOCKED;
                default -> ErrorCode.GYM_PENDING_DELETION;
            }, "This gym is not taking registrations right now. Contact the gym.");
        }
        if (!Boolean.TRUE.equals(request.healthDataConsent())) {
            throw new BusinessException(ErrorCode.CONSENT_REQUIRED, "Please agree to the storage of your health and activity data.",
                    List.of(new ApiResponse.FieldErrorItem("healthDataConsent", "Consent is required to join")));
        }
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }

        Instant now = Instant.now(clock);
        User member;
        try {
            member = userRepository.saveAndFlush(User.builder()
                    .role(Role.MEMBER)
                    .gymId(gym.getId())
                    .branchId(branch.getId())
                    .fullName(request.fullName().trim())
                    .email(email)
                    .phone(request.phone())
                    .passwordHash(passwordEncoder.encode(request.password()))
                    .status("PENDING")
                    .createdAt(now)
                    .build());
        } catch (DataIntegrityViolationException e) {
            throw duplicateEmail();
        }
        memberProfileRepository.save(MemberProfile.builder()
                .userId(member.getId())
                .gymId(gym.getId())
                .branchId(branch.getId())
                .gender(request.gender())
                .dateOfBirth(request.dateOfBirth())
                .healthDataConsent(true)
                .consentAt(now)
                .createdAt(now)
                .build());
        referralService.recordJoin(gym, member, request.ref());
        notificationService.notifyBranchStaff(gym.getId(), branch.getId(), NotificationType.NEW_REGISTRATION, "New registration",
                member.getFullName() + " registered at " + branch.getName() + " and is waiting for approval.",
                "NEW_REGISTRATION:" + member.getId());
        events.publishEvent(new MemberDecisionEvents.MemberJoined(member.getEmail(), member.getFullName(), gym.getName(),
                branch.getName(), gym.getLogoUrl(), gym.getGymCode()));
        return new MemberJoinResponse(member.getId(), member.getStatus(), gym.getName(), branch.getName());
    }

    private Branch branch(String token) {
        return branchRepository.findByMemberQrToken(token).orElseThrow(MemberJoinService::unknownLink);
    }

    private static BusinessException duplicateEmail() {
        return new BusinessException(ErrorCode.DUPLICATE, "An account with this email already exists",
                List.of(new ApiResponse.FieldErrorItem("email", "Email is already registered")));
    }

    /** Unknown QR tokens are 404 without saying more. */
    private static BusinessException unknownLink() {
        return new BusinessException(ErrorCode.NOT_FOUND, "This join link is not valid. Ask the gym for the current QR poster.");
    }
}
