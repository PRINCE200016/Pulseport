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
import com.pulseport.platform.PlatformSettingsRepository;
import com.pulseport.platform.SubscriptionPlanRepository;
import com.pulseport.registration.dto.GymRegistrationRequest;
import com.pulseport.registration.dto.GymRegistrationResponse;
import com.pulseport.registration.dto.PublicPlanDto;
import com.pulseport.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * Public gym registration through the fixed platform QR (spec 4.1, BR-01..BR-03). Creates the gym
 * (PENDING), its first branch (INACTIVE until approval) and the owner account (PENDING) in one
 * transaction. Gym and branch codes are issued only on approval.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GymRegistrationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PlatformSettingsRepository platformSettingsRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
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
        String email = owner.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }

        Instant now = Instant.now(clock);
        Gym gym = gymRepository.save(Gym.builder()
                .name(request.gym().name().trim())
                .ownerName(owner.fullName().trim())
                .email(email)
                .phone(owner.phone())
                .address(trimToNull(request.gym().address()))
                .city(request.gym().city().trim())
                .state(request.gym().state().trim())
                .status(GymStatus.PENDING)
                .createdAt(now)
                .build());

        GymRegistrationRequest.BranchDetails firstBranch = request.firstBranch();
        branchRepository.save(Branch.builder()
                .gymId(gym.getId())
                .name(firstBranch.name().trim())
                .address(trimToNull(firstBranch.address()))
                .city(firstBranch.city().trim())
                .phone(firstBranch.phone() != null ? firstBranch.phone() : owner.phone())
                .status(BranchStatus.INACTIVE)
                .memberQrToken(newQrToken())
                .createdAt(now)
                .build());

        try {
            userRepository.saveAndFlush(User.builder()
                    .role(Role.GYM_OWNER)
                    .gymId(gym.getId())
                    .fullName(owner.fullName().trim())
                    .email(email)
                    .phone(owner.phone())
                    .passwordHash(passwordEncoder.encode(owner.password()))
                    .status("PENDING")
                    .createdAt(now)
                    .build());
        } catch (DataIntegrityViolationException e) {
            // Concurrent registration with the same email passed the existence check.
            throw duplicateEmail();
        }

        log.info("Gym registration received: gymId={}", gym.getId());
        return new GymRegistrationResponse(gym.getName(), gym.getStatus());
    }

    @Transactional(readOnly = true)
    public List<PublicPlanDto> activePlans() {
        return subscriptionPlanRepository.findByIsActiveTrue().stream()
                .sorted(Comparator.comparing(p -> p.getPrice()))
                .map(PublicPlanDto::from)
                .toList();
    }

    /** Fixed branch QR token: 32 random bytes as 64 hex characters. */
    static String newQrToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static BusinessException duplicateEmail() {
        return new BusinessException(ErrorCode.DUPLICATE, "An account with this email already exists",
                List.of(new ApiResponse.FieldErrorItem("owner.email", "Email is already registered")));
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
