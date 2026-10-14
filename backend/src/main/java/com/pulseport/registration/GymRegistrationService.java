package com.pulseport.registration;

import com.pulseport.audit.Audited;
import com.pulseport.auth.SetPasswordService;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PublicUrls;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.MemberQrTokens;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.member.MemberCreationService;
import com.pulseport.notification.EmailService;
import com.pulseport.platform.PlatformSettingsRepository;
import com.pulseport.platform.SubscriptionPlanRepository;
import com.pulseport.platform.dto.CreateGymRequest;
import com.pulseport.registration.dto.GymRegistrationRequest;
import com.pulseport.registration.dto.GymRegistrationResponse;
import com.pulseport.registration.dto.PublicPlanDto;
import com.pulseport.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Gym registration (spec 4.1, BR-01..BR-03): through the fixed platform QR, or added by the Platform
 * Admin. Creates the gym (PENDING), its first branch (INACTIVE until approval) and the owner account
 * (PENDING) in one transaction. Gym and branch codes are issued only on approval.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GymRegistrationService {

    private final PlatformSettingsRepository platformSettingsRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SetPasswordService setPasswordService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** @throws BusinessException NOT_FOUND when the token is not the platform registration token */
    @Transactional(readOnly = true)
    public void validateToken(String token) {
        if (token == null || token.isBlank() || platformSettingsRepository.findByGymRegistrationToken(token).isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Registration link is invalid");
        }
    }

    @Transactional
    public GymRegistrationResponse register(String token, GymRegistrationRequest request) {
        validateToken(token);
        GymRegistrationRequest.OwnerDetails owner = request.owner();
        Gym gym = createPending(request.gym(), request.firstBranch(), owner.fullName(), owner.email(), owner.phone(),
                passwordEncoder.encode(owner.password()), request.referralCode());
        events.publishEvent(new com.pulseport.platform.GymDecisionEvents.GymRegistered(gym.getEmail(), owner.fullName().trim(),
                gym.getName()));
        log.info("Gym registration received: gymId={}", gym.getId());
        return new GymRegistrationResponse(gym.getName(), gym.getStatus());
    }

    /**
     * A gym added by the Platform Admin: created PENDING exactly like a QR registration, so the normal
     * approval applies. The owner has no usable password and is emailed a set-password link after
     * commit.
     *
     * @return the new gym's id
     */
    @Transactional
    @Audited(action = "GYM_CREATED_BY_ADMIN", targetType = "GYM", targetId = "#result", gymId = "#result",
            details = "{gymName: #request.gym().name()}")
    public Long createByAdmin(CreateGymRequest request) {
        CreateGymRequest.OwnerContact owner = request.owner();
        Gym gym = createPending(request.gym(), request.firstBranch(), owner.fullName(), owner.email(), owner.phone(),
                MemberCreationService.NO_PASSWORD, request.referralCode());
        User user = userRepository.findByEmailIgnoreCase(gym.getEmail()).orElseThrow();
        events.publishEvent(new OwnerInvited(user.getEmail(), user.getFullName(), gym.getName(),
                setPasswordService.issue(user.getId())));
        log.info("Gym added by the platform admin: gymId={}", gym.getId());
        return gym.getId();
    }

    @Transactional(readOnly = true)
    public List<PublicPlanDto> activePlans() {
        return subscriptionPlanRepository.findByIsActiveTrue().stream()
                .sorted(Comparator.comparing(p -> p.getPrice()))
                .map(PublicPlanDto::from)
                .toList();
    }

    /** Gym (PENDING), first branch (INACTIVE) and owner account (PENDING) in the caller's transaction. */
    private Gym createPending(GymRegistrationRequest.GymDetails gymDetails, GymRegistrationRequest.BranchDetails firstBranch,
                              String ownerName, String ownerEmail, String ownerPhone, String passwordHash,
                              String referralCode) {
        Long referrer = referrer(referralCode);
        String email = ownerEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }

        Instant now = Instant.now(clock);
        Gym gym = gymRepository.save(Gym.builder()
                .name(gymDetails.name().trim())
                .ownerName(ownerName.trim())
                .email(email)
                .phone(ownerPhone)
                .address(trimToNull(gymDetails.address()))
                .city(gymDetails.city().trim())
                .state(gymDetails.state().trim())
                .status(GymStatus.PENDING)
                .createdAt(now)
                .referredByGymId(referrer)
                .build());

        branchRepository.save(Branch.builder()
                .gymId(gym.getId())
                .name(firstBranch.name().trim())
                .address(trimToNull(firstBranch.address()))
                .city(firstBranch.city().trim())
                .phone(firstBranch.phone() != null ? firstBranch.phone() : ownerPhone)
                .status(BranchStatus.INACTIVE)
                .memberQrToken(MemberQrTokens.newToken())
                .createdAt(now)
                .build());

        try {
            userRepository.saveAndFlush(User.builder()
                    .role(Role.GYM_OWNER)
                    .gymId(gym.getId())
                    .fullName(ownerName.trim())
                    .email(email)
                    .phone(ownerPhone)
                    .passwordHash(passwordHash)
                    .status("PENDING")
                    .createdAt(now)
                    .build());
        } catch (DataIntegrityViolationException e) {
            // Concurrent registration with the same email passed the existence check.
            throw duplicateEmail();
        }
        return gym;
    }

    /**
     * The referring gym for a code such as GYM0007 (W2, D43); null without a code. An unknown or deleted
     * gym is a field error, so a typo is noticed instead of silently losing the referral.
     */
    private Long referrer(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return gymRepository.findByGymCode(code.trim().toUpperCase(Locale.ROOT))
                .filter(g -> g.getStatus() != GymStatus.DELETED)
                .map(Gym::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION_ERROR, "No gym has this code",
                        List.of(new ApiResponse.FieldErrorItem("referralCode", "No gym has this code. Check it or leave it empty."))));
    }

    private static BusinessException duplicateEmail() {
        return new BusinessException(ErrorCode.DUPLICATE, "An account with this email already exists",
                List.of(new ApiResponse.FieldErrorItem("owner.email", "Email is already registered")));
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** The raw set-password token lives only here and in the email; never logged or audited. */
    public record OwnerInvited(String email, String fullName, String gymName, String setPasswordToken) {
        @Override
        public String toString() {
            return "OwnerInvited[gymName=" + gymName + "]";
        }
    }

    /** Emails the owner of an admin-added gym their set-password link after the gym has committed. */
    @Component
    @RequiredArgsConstructor
    public static class OwnerInviteListener {

        private final EmailService emailService;
        private final PublicUrls publicUrls;

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onInvited(OwnerInvited event) {
            emailService.sendOwnerSetPasswordLink(event.email(), event.fullName(), event.gymName(),
                    publicUrls.setPassword(event.setPasswordToken()));
        }
    }
}
