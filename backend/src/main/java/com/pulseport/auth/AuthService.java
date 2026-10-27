package com.pulseport.auth;

import com.pulseport.auth.dto.*;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PhoneNumbers;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.notification.EmailService;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.GymStatusCache;
import com.pulseport.security.JwtService;
import com.pulseport.security.RefreshTokenService;
import com.pulseport.security.Role;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    public static final String DEV_DEFAULT_OTP_SECRET = "bG9jYWwtZGV2LW9ubHktcHVsc2Vwb3J0LW90cC1zZWNyZXQta2V5LTQ4Ynl0ZXM=";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordResetOtpRepository otpRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final EmailService emailService;
    private final OtpProperties otpProperties;
    private final Environment environment;
    private final Clock clock;
    private final GymStatusCache gymStatusCache;
    private final AccountStateCache accountStateCache;
    private final GymRepository gymRepository;
    private final PlanFeatureGuard planFeatureGuard;

    /**
     * Hash checked when the account does not exist, so an unknown identifier costs the same BCrypt
     * work as a wrong password. Generated with the real encoder so the cost factor always matches.
     */
    private volatile String dummyPasswordHash;

    public record LoginAuthResult(LoginResponse response, String rawRefreshToken) {}
    public record RefreshAuthResult(RefreshResponse response, String rawRefreshToken) {}
    public record ChangePasswordResult(String accessToken, String rawRefreshToken) {}

    @PostConstruct
    void init() {
        if (environment != null && Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
            if (otpProperties.secret() == null || otpProperties.secret().isBlank() || DEV_DEFAULT_OTP_SECRET.equals(otpProperties.secret().trim())) {
                throw new IllegalStateException(
                        "Startup failed: Active profile is 'prod' but pulseport.otp.secret is missing, blank, or equals the insecure dev default secret. "
                                + "A secure OTP_SECRET environment variable must be provided in production.");
            }
        }
    }

    @Transactional
    public LoginAuthResult login(LoginRequest request) {
        String identifier = request.getEffectiveIdentifier();
        if (identifier == null || identifier.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        Optional<User> userOpt = resolveUserByIdentifier(identifier, request.getPassword());
        if (userOpt.isEmpty()) {
            // Constant-time defense: run dummy BCrypt check so timing does not leak non-existence
            passwordEncoder.matches(request.getPassword(), dummyPasswordHash());
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        User user = userOpt.get();

        // 1. Password check FIRST before revealing any account status
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        // 2. Status checks ONLY after password verification succeeds
        String status = user.getStatus() != null ? user.getStatus().toUpperCase() : "PENDING";
        switch (status) {
            case "PENDING" -> throw new BusinessException(ErrorCode.ACCOUNT_PENDING);
            case "REJECTED" -> {
                String reason = user.getRejectionReason() != null && !user.getRejectionReason().isBlank()
                        ? user.getRejectionReason()
                        : ErrorCode.ACCOUNT_REJECTED.getDefaultMessage();
                throw new BusinessException(ErrorCode.ACCOUNT_REJECTED, reason);
            }
            case "INACTIVE" -> throw new BusinessException(ErrorCode.ACCOUNT_INACTIVE);
            case "ACTIVE" -> { /* Allowed */ }
            default -> throw new BusinessException(ErrorCode.ACCOUNT_INACTIVE);
        }

        // 3. Gym status (spec 4.6): BLOCKED / DELETION_SCHEDULED block login. ON_HOLD and GRACE may
        //    log in; SubscriptionGuardFilter handles them on every request.
        rejectLoginForBlockedGym(user);
        rejectInactiveBranch(user);

        user.setLastLoginAt(Instant.now(clock));
        userRepository.save(user);

        boolean mustChangePassword = Boolean.TRUE.equals(user.getMustChangePassword());

        String accessToken = jwtService.createAccessToken(
                user.getId(),
                user.getRole(),
                user.getGymId(),
                user.getBranchId(),
                mustChangePassword
        );

        String rawRefreshToken = refreshTokenService.create(user.getId());

        LoginResponse loginResponse = new LoginResponse(
                accessToken,
                UserSummaryDto.from(user),
                mustChangePassword
        );

        return new LoginAuthResult(loginResponse, rawRefreshToken);
    }

    /** Branch Admins and Members of a deactivated branch cannot sign in or refresh (BR-13). */
    private void rejectInactiveBranch(User user) {
        if ((user.getRole() == Role.BRANCH_ADMIN || user.getRole() == Role.MEMBER) && user.getBranchId() != null
                && accountStateCache.branchStatus(user.getBranchId()).orElse(BranchStatus.INACTIVE) != BranchStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.BRANCH_INACTIVE);
        }
    }

    private void rejectLoginForBlockedGym(User user) {
        if (user.getRole() == Role.PLATFORM_ADMIN || user.getGymId() == null) {
            return;
        }
        String gymStatus = gymStatusCache.getStatus(user.getGymId());
        if (gymStatus == null) {
            return;
        }
        switch (gymStatus.toUpperCase()) {
            case "BLOCKED" -> throw new BusinessException(ErrorCode.GYM_BLOCKED);
            case "REJECTED" -> throw new BusinessException(ErrorCode.GYM_REJECTED);
            case "DELETION_SCHEDULED", "DELETED", GymStatusCache.NOT_FOUND ->
                    throw new BusinessException(ErrorCode.GYM_PENDING_DELETION);
            default -> { /* ACTIVE, GRACE, ON_HOLD: login allowed */ }
        }
    }

    private String dummyPasswordHash() {
        String hash = dummyPasswordHash;
        if (hash == null) {
            byte[] random = new byte[16];
            SECURE_RANDOM.nextBytes(random);
            hash = passwordEncoder.encode(HexFormat.of().formatHex(random));
            dummyPasswordHash = hash;
        }
        return hash;
    }

    /**
     * Email, or a phone number that belongs to exactly one account. A phone shared by several
     * accounts is PHONE_LOGIN_AMBIGUOUS only when the password matches one of them; otherwise it is
     * INVALID_CREDENTIALS, so the error never reveals that a number is shared to someone who does
     * not know a password.
     */
    private Optional<User> resolveUserByIdentifier(String identifier, String password) {
        if (identifier.contains("@")) {
            return userRepository.findByEmailIgnoreCase(identifier);
        }

        // Check if an account exists with this email directly
        Optional<User> byEmail = userRepository.findByEmailIgnoreCase(identifier);
        if (byEmail.isPresent()) {
            return byEmail;
        }

        // A Branch Admin's staff ID (D80)
        Optional<User> byStaffCode = userRepository.findByStaffCode(identifier.trim().toUpperCase(java.util.Locale.ROOT));
        if (byStaffCode.isPresent()) {
            return byStaffCode;
        }

        // Otherwise check phone numbers
        List<User> usersByPhone = userRepository.findAllByPhone(PhoneNumbers.normalize(identifier));
        if (usersByPhone.size() > 1) {
            boolean knowsAPassword = usersByPhone.stream()
                    .anyMatch(u -> u.getPasswordHash() != null && passwordEncoder.matches(password, u.getPasswordHash()));
            throw new BusinessException(knowsAPassword ? ErrorCode.PHONE_LOGIN_AMBIGUOUS : ErrorCode.INVALID_CREDENTIALS);
        }
        if (usersByPhone.size() == 1) {
            return Optional.of(usersByPhone.get(0));
        }

        return Optional.empty();
    }

    @Transactional
    public RefreshAuthResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Refresh token is missing");
        }

        RefreshTokenService.RotationResult rotation = refreshTokenService.rotateWithUser(rawRefreshToken);
        User user = userRepository.findById(rotation.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TOKEN_INVALID, "User not found"));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCOUNT_INACTIVE, "User account is not active");
        }
        rejectInactiveBranch(user);

        String newAccessToken = jwtService.createAccessToken(
                user.getId(),
                user.getRole(),
                user.getGymId(),
                user.getBranchId(),
                Boolean.TRUE.equals(user.getMustChangePassword())
        );

        return new RefreshAuthResult(new RefreshResponse(newAccessToken), rotation.rawToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenService.revoke(rawRefreshToken);
        }
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email);

        if (userOpt.isPresent()) {
            Instant now = Instant.now(clock);
            // Invalidate all previous unused OTPs for this user/email
            otpRepository.invalidateAllUnusedByEmail(email, now);

            int code = SECURE_RANDOM.nextInt(900_000) + 100_000;
            String otp = String.valueOf(code);
            String hmacHash = computeOtpHmac(otp);

            PasswordResetOtp otpEntity = PasswordResetOtp.builder()
                    .email(email)
                    .otpHash(hmacHash)
                    .expiresAt(now.plusSeconds(otpProperties.ttlMin() * 60L))
                    .attempts(0)
                    .maxAttempts(otpProperties.maxAttempts())
                    .createdAt(now)
                    .build();

            otpRepository.save(otpEntity);
            // Async email sending guarantees response time does not leak existence
            emailService.sendPasswordResetOtp(email, otp);
        }
    }

    /**
     * Failed attempts must be committed even though the method then throws; otherwise the attempt
     * counter is rolled back and the 6-digit code can be brute-forced.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public void resetPassword(ResetPasswordRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        PasswordResetOtp otpRecord = otpRepository.findTopUnusedByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid or expired reset code"));

        if (otpRecord.getAttempts() >= otpRecord.getMaxAttempts()) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Too many failed attempts. Please request a new code");
        }

        Instant now = Instant.now(clock);
        if (otpRecord.isExpired(now)) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Reset code has expired");
        }

        String providedHash = computeOtpHmac(request.getOtp().trim());
        if (!MessageDigest.isEqual(providedHash.getBytes(StandardCharsets.UTF_8), otpRecord.getOtpHash().getBytes(StandardCharsets.UTF_8))) {
            otpRecord.setAttempts(otpRecord.getAttempts() + 1);
            otpRepository.save(otpRecord);
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid reset code");
        }

        // Successfully used OTP is marked used and can never be reused
        otpRecord.setUsedAt(now);
        otpRepository.save(otpRecord);

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS, "User not found"));

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);

        refreshTokenService.revokeAllForUser(user.getId());
        accountStateCache.evictUser(user.getId());
    }

    @Transactional
    public ChangePasswordResult changePassword(Long userId, ChangePasswordRequest request) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Authentication required");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Current password is incorrect");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);

        // End every other session, then give this one a fresh access token (mcp=false) and a fresh
        // refresh token, so the revocation above does not log the caller out at the next refresh.
        refreshTokenService.revokeAllForUser(user.getId());
        accountStateCache.evictUser(user.getId());

        String accessToken = jwtService.createAccessToken(
                user.getId(),
                user.getRole(),
                user.getGymId(),
                user.getBranchId(),
                false
        );
        return new ChangePasswordResult(accessToken, refreshTokenService.create(user.getId()));
    }

    @Transactional(readOnly = true)
    public UserSummaryDto me(Long userId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Authentication required");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));

        // Gym name and logo brand the app header for gym users (M6.3)
        Gym gym = user.getGymId() == null ? null : gymRepository.findById(user.getGymId()).orElse(null);
        return UserSummaryDto.from(user, gym, gym == null ? null : planFeatureGuard.features(gym));
    }

    public String computeOtpHmac(String otp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            byte[] keyBytes = otpProperties.secret().getBytes(StandardCharsets.UTF_8);
            mac.init(new SecretKeySpec(keyBytes, "HmacSHA256"));
            byte[] hash = mac.doFinal(otp.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to calculate HMAC-SHA256 for OTP", e);
        }
    }
}
