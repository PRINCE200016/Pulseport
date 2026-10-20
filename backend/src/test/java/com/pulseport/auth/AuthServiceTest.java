package com.pulseport.auth;

import com.pulseport.auth.dto.*;
import com.pulseport.common.BusinessException;
import com.pulseport.notification.EmailService;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.GymStatusCache;
import com.pulseport.security.JwtService;
import com.pulseport.security.RefreshTokenService;
import com.pulseport.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private com.pulseport.gym.GymRepository gymRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordResetOtpRepository otpRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private EmailService emailService;

    @Mock
    private Environment environment;

    @Mock
    private GymStatusCache gymStatusCache;

    @Mock
    private AccountStateCache accountStateCache;

    @Mock
    private PlanFeatureGuard planFeatureGuard;

    private OtpProperties otpProperties;
    private Clock fixedClock;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-10-10T00:00:00Z"), ZoneOffset.UTC);
        otpProperties = new OtpProperties("test-otp-secret-very-long-string-for-testing-only-32-chars", 10, 5);
        authService = new AuthService(
                userRepository,
                otpRepository,
                passwordEncoder,
                jwtService,
                refreshTokenService,
                emailService,
                otpProperties,
                environment,
                fixedClock,
                gymStatusCache,
                accountStateCache,
                gymRepository,
                planFeatureGuard
        );
        // Branch users belong to an active branch unless a test says otherwise
        lenient().when(accountStateCache.branchStatus(any())).thenReturn(Optional.of(BranchStatus.ACTIVE));
    }

    @Nested
    @DisplayName("login tests")
    class LoginTests {

        @Test
        @DisplayName("successful login with email returns access token, user summary, mustChangePassword flag")
        void loginSuccess() {
            User user = User.builder()
                    .id(1L)
                    .email("owner@gym.com")
                    .phone("1234567890")
                    .fullName("Gym Owner")
                    .role(Role.GYM_OWNER)
                    .gymId(10L)
                    .status("ACTIVE")
                    .passwordHash("hashed-pw")
                    .mustChangePassword(true)
                    .build();

            when(userRepository.findByEmailIgnoreCase("owner@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("password123", "hashed-pw")).thenReturn(true);
            when(jwtService.createAccessToken(1L, Role.GYM_OWNER, 10L, null, true)).thenReturn("jwt.access.token");
            when(refreshTokenService.create(1L)).thenReturn("raw-refresh-token");

            LoginRequest request = LoginRequest.builder()
                    .email("owner@gym.com")
                    .password("password123")
                    .build();

            AuthService.LoginAuthResult result = authService.login(request);

            assertThat(result.response().accessToken()).isEqualTo("jwt.access.token");
            assertThat(result.response().mustChangePassword()).isTrue();
            assertThat(result.response().user().email()).isEqualTo("owner@gym.com");
            assertThat(result.rawRefreshToken()).isEqualTo("raw-refresh-token");
            verify(userRepository).save(user);
            assertThat(user.getLastLoginAt()).isEqualTo(Instant.now(fixedClock));
        }

        @Test
        @DisplayName("successful login with phone when exactly one user matches")
        void loginSuccessSinglePhone() {
            User user = User.builder()
                    .id(2L)
                    .email("member@gym.com")
                    .phone("9876543210")
                    .fullName("Member Single")
                    .role(Role.MEMBER)
                    .gymId(10L)
                    .branchId(5L)
                    .status("ACTIVE")
                    .passwordHash("hashed-pw")
                    .mustChangePassword(false)
                    .build();

            when(userRepository.findByEmailIgnoreCase("9876543210")).thenReturn(Optional.empty());
            when(userRepository.findAllByPhone("9876543210")).thenReturn(List.of(user));
            when(passwordEncoder.matches("password123", "hashed-pw")).thenReturn(true);
            when(jwtService.createAccessToken(2L, Role.MEMBER, 10L, 5L, false)).thenReturn("jwt.member.token");
            when(refreshTokenService.create(2L)).thenReturn("raw-refresh-token");

            LoginRequest request = LoginRequest.builder()
                    .phone("9876543210")
                    .password("password123")
                    .build();

            AuthService.LoginAuthResult result = authService.login(request);
            assertThat(result.response().accessToken()).isEqualTo("jwt.member.token");
            assertThat(result.response().user().phone()).isEqualTo("9876543210");
        }

        @Test
        @DisplayName("shared phone with a wrong password is INVALID_CREDENTIALS, never revealing the phone is shared")
        void loginSharedPhoneWrongPassword() {
            User user1 = User.builder().id(1L).email("user1@gym.com").phone("9876543210").passwordHash("h1").build();
            User user2 = User.builder().id(2L).email("user2@gym.com").phone("9876543210").passwordHash("h2").build();
            when(userRepository.findByEmailIgnoreCase("9876543210")).thenReturn(Optional.empty());
            when(userRepository.findAllByPhone("9876543210")).thenReturn(List.of(user1, user2));
            when(passwordEncoder.matches(eq("guess"), any())).thenReturn(false);

            LoginRequest request = LoginRequest.builder().phone("9876543210").password("guess").build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
        }

        @Test
        @DisplayName("phone login when multiple users match returns PHONE_LOGIN_AMBIGUOUS (400)")
        void loginAmbiguousPhone() {
            User user1 = User.builder().id(1L).email("user1@gym.com").phone("9876543210").passwordHash("h1").build();
            User user2 = User.builder().id(2L).email("user2@gym.com").phone("9876543210").passwordHash("h2").build();

            when(userRepository.findByEmailIgnoreCase("9876543210")).thenReturn(Optional.empty());
            when(userRepository.findAllByPhone("9876543210")).thenReturn(List.of(user1, user2));
            lenient().when(passwordEncoder.matches("password123", "h1")).thenReturn(false);
            when(passwordEncoder.matches("password123", "h2")).thenReturn(true);

            LoginRequest request = LoginRequest.builder()
                    .phone("9876543210")
                    .password("password123")
                    .build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.PHONE_LOGIN_AMBIGUOUS));
        }

        @Test
        @DisplayName("unknown user runs dummy BCrypt check to prevent timing attack and throws generic INVALID_CREDENTIALS")
        void loginUnknownUserRunsDummyBCrypt() {
            when(userRepository.findByEmailIgnoreCase("unknown@gym.com")).thenReturn(Optional.empty());
            when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$generated-dummy-hash");

            LoginRequest request = LoginRequest.builder()
                    .email("unknown@gym.com")
                    .password("any-pw")
                    .build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
            assertThatThrownBy(() -> authService.login(request)).isInstanceOf(BusinessException.class);

            // Dummy BCrypt check ran against a hash produced by the real encoder, generated only once
            verify(passwordEncoder, times(2)).matches("any-pw", "$2a$10$generated-dummy-hash");
            verify(passwordEncoder, times(1)).encode(anyString());
        }

        @Test
        @DisplayName("correct password but gym BLOCKED -> GYM_BLOCKED; no tokens issued")
        void loginBlockedGymRejected() {
            User user = User.builder()
                    .id(11L).email("ba@gym.com").role(Role.BRANCH_ADMIN).gymId(4L).branchId(9L)
                    .status("ACTIVE").passwordHash("hash").build();
            when(userRepository.findByEmailIgnoreCase("ba@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
            when(gymStatusCache.getStatus(4L)).thenReturn("BLOCKED");

            LoginRequest request = LoginRequest.builder().email("ba@gym.com").password("pw").build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.GYM_BLOCKED));
            verify(refreshTokenService, never()).create(any());
        }

        @Test
        @DisplayName("gym ON_HOLD still allows login (spec 4.6: login allowed, 'Service on hold' screen)")
        void loginOnHoldGymAllowed() {
            User user = User.builder()
                    .id(12L).email("m@gym.com").role(Role.MEMBER).gymId(4L).branchId(9L)
                    .status("ACTIVE").passwordHash("hash").build();
            when(userRepository.findByEmailIgnoreCase("m@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
            when(gymStatusCache.getStatus(4L)).thenReturn("ON_HOLD");
            when(jwtService.createAccessToken(12L, Role.MEMBER, 4L, 9L, false)).thenReturn("token");
            when(refreshTokenService.create(12L)).thenReturn("refresh");

            LoginRequest request = LoginRequest.builder().email("m@gym.com").password("pw").build();

            assertThat(authService.login(request).response().accessToken()).isEqualTo("token");
        }

        @Test
        @DisplayName("member of a deactivated branch cannot log in (BRANCH_INACTIVE)")
        void loginInactiveBranchRejected() {
            User user = User.builder()
                    .id(13L).email("m2@gym.com").role(Role.MEMBER).gymId(4L).branchId(9L)
                    .status("ACTIVE").passwordHash("hash").build();
            when(userRepository.findByEmailIgnoreCase("m2@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
            when(gymStatusCache.getStatus(4L)).thenReturn("ACTIVE");
            when(accountStateCache.branchStatus(9L)).thenReturn(Optional.of(BranchStatus.INACTIVE));

            LoginRequest request = LoginRequest.builder().email("m2@gym.com").password("pw").build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.BRANCH_INACTIVE));
            verify(refreshTokenService, never()).create(any());
        }

        @Test
        @DisplayName("wrong password throws generic INVALID_CREDENTIALS before checking status")
        void loginWrongPasswordThrowsInvalidCredentials() {
            User user = User.builder()
                    .id(1L)
                    .email("owner@gym.com")
                    .passwordHash("hashed-pw")
                    .status("PENDING") // Even if pending, wrong password should give INVALID_CREDENTIALS!
                    .build();

            when(userRepository.findByEmailIgnoreCase("owner@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("wrong-pw", "hashed-pw")).thenReturn(false);

            LoginRequest request = LoginRequest.builder()
                    .email("owner@gym.com")
                    .password("wrong-pw")
                    .build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
        }

        @Test
        @DisplayName("PENDING user status returned ONLY AFTER correct password")
        void loginPendingStatusAfterCorrectPassword() {
            User user = User.builder()
                    .id(1L)
                    .email("pending@gym.com")
                    .passwordHash("hashed-pw")
                    .status("PENDING")
                    .build();

            when(userRepository.findByEmailIgnoreCase("pending@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("password", "hashed-pw")).thenReturn(true);

            LoginRequest request = LoginRequest.builder()
                    .email("pending@gym.com")
                    .password("password")
                    .build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_PENDING));
        }

        @Test
        @DisplayName("REJECTED user status returned with reason ONLY AFTER correct password")
        void loginRejectedStatusAfterCorrectPassword() {
            User user = User.builder()
                    .id(1L)
                    .email("rejected@gym.com")
                    .passwordHash("hashed-pw")
                    .status("REJECTED")
                    .rejectionReason("Incomplete business documents")
                    .build();

            when(userRepository.findByEmailIgnoreCase("rejected@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("password", "hashed-pw")).thenReturn(true);

            LoginRequest request = LoginRequest.builder()
                    .email("rejected@gym.com")
                    .password("password")
                    .build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_REJECTED);
                        assertThat(ex.getMessage()).isEqualTo("Incomplete business documents");
                    });
        }

        @Test
        @DisplayName("INACTIVE user status returned ONLY AFTER correct password")
        void loginInactiveStatusAfterCorrectPassword() {
            User user = User.builder()
                    .id(1L)
                    .email("inactive@gym.com")
                    .passwordHash("hashed-pw")
                    .status("INACTIVE")
                    .build();

            when(userRepository.findByEmailIgnoreCase("inactive@gym.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("password", "hashed-pw")).thenReturn(true);

            LoginRequest request = LoginRequest.builder()
                    .email("inactive@gym.com")
                    .password("password")
                    .build();

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_INACTIVE));
        }
    }

    @Nested
    @DisplayName("refresh & logout tests")
    class RefreshAndLogoutTests {

        @Test
        @DisplayName("refresh rotates refresh token and returns new access token")
        void refreshSuccess() {
            User user = User.builder()
                    .id(2L)
                    .role(Role.BRANCH_ADMIN)
                    .gymId(5L)
                    .branchId(15L)
                    .status("ACTIVE")
                    .mustChangePassword(false)
                    .build();

            when(refreshTokenService.rotateWithUser("old-raw-token"))
                    .thenReturn(new RefreshTokenService.RotationResult("new-raw-token", 2L));
            when(userRepository.findById(2L)).thenReturn(Optional.of(user));
            when(jwtService.createAccessToken(2L, Role.BRANCH_ADMIN, 5L, 15L, false)).thenReturn("new-access-jwt");

            AuthService.RefreshAuthResult result = authService.refresh("old-raw-token");

            assertThat(result.response().accessToken()).isEqualTo("new-access-jwt");
            assertThat(result.rawRefreshToken()).isEqualTo("new-raw-token");
        }

        @Test
        @DisplayName("logout revokes the refresh token")
        void logoutSuccess() {
            authService.logout("raw-token-to-revoke");
            verify(refreshTokenService).revoke("raw-token-to-revoke");
        }
    }

    @Nested
    @DisplayName("forgot & reset password tests")
    class ForgotAndResetPasswordTests {

        @Test
        @DisplayName("forgotPassword invalidates previous unused OTPs and saves HMAC-hashed OTP")
        void forgotPasswordUserExists() {
            User user = User.builder()
                    .id(3L)
                    .email("test@pulseport.com")
                    .build();

            when(userRepository.findByEmailIgnoreCase("test@pulseport.com")).thenReturn(Optional.of(user));

            ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                    .email("test@pulseport.com")
                    .build();

            authService.forgotPassword(request);

            verify(otpRepository).invalidateAllUnusedByEmail(eq("test@pulseport.com"), eq(Instant.now(fixedClock)));

            ArgumentCaptor<PasswordResetOtp> captor = ArgumentCaptor.forClass(PasswordResetOtp.class);
            verify(otpRepository).save(captor.capture());
            PasswordResetOtp savedOtp = captor.getValue();

            assertThat(savedOtp.getEmail()).isEqualTo("test@pulseport.com");
            assertThat(savedOtp.getOtpHash()).hasSize(64); // 256 bits = 64 hex chars
            assertThat(savedOtp.getAttempts()).isZero();
            assertThat(savedOtp.getMaxAttempts()).isEqualTo(5);

            verify(emailService).sendPasswordResetOtp(eq("test@pulseport.com"), anyString());
        }

        @Test
        @DisplayName("forgotPassword does not leak user absence")
        void forgotPasswordUserDoesNotExist() {
            when(userRepository.findByEmailIgnoreCase("nobody@pulseport.com")).thenReturn(Optional.empty());

            ForgotPasswordRequest request = ForgotPasswordRequest.builder()
                    .email("nobody@pulseport.com")
                    .build();

            assertThatCode(() -> authService.forgotPassword(request)).doesNotThrowAnyException();
            verify(otpRepository, never()).save(any());
            verify(emailService, never()).sendPasswordResetOtp(any(), any());
        }

        @Test
        @DisplayName("resetPassword successfully verifies OTP with constant time comparison, marks used, and revokes all refresh tokens")
        void resetPasswordSuccess() {
            String rawOtp = "123456";
            String hmac = authService.computeOtpHmac(rawOtp);

            PasswordResetOtp otpRecord = PasswordResetOtp.builder()
                    .id(10L)
                    .email("user@pulseport.com")
                    .otpHash(hmac)
                    .expiresAt(Instant.now(fixedClock).plusSeconds(300))
                    .attempts(0)
                    .maxAttempts(5)
                    .build();

            User user = User.builder()
                    .id(5L)
                    .email("user@pulseport.com")
                    .passwordHash("old-hash")
                    .mustChangePassword(true)
                    .build();

            when(otpRepository.findTopUnusedByEmail("user@pulseport.com")).thenReturn(Optional.of(otpRecord));
            when(userRepository.findByEmailIgnoreCase("user@pulseport.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.encode("NewSecret123!")).thenReturn("new-encoded-hash");

            ResetPasswordRequest request = ResetPasswordRequest.builder()
                    .email("user@pulseport.com")
                    .otp(rawOtp)
                    .newPassword("NewSecret123!")
                    .build();

            authService.resetPassword(request);

            assertThat(otpRecord.getUsedAt()).isEqualTo(Instant.now(fixedClock));
            verify(otpRepository).save(otpRecord);

            assertThat(user.getPasswordHash()).isEqualTo("new-encoded-hash");
            assertThat(user.getMustChangePassword()).isFalse();
            verify(userRepository).save(user);

            verify(refreshTokenService).revokeAllForUser(5L);
        }

        @Test
        @DisplayName("resetPassword: used OTP cannot be reused")
        void resetPasswordUsedOtpCannotBeReused() {
            // Once used, findTopUnusedByEmail returns empty
            when(otpRepository.findTopUnusedByEmail("user@pulseport.com")).thenReturn(Optional.empty());

            ResetPasswordRequest request = ResetPasswordRequest.builder()
                    .email("user@pulseport.com")
                    .otp("123456")
                    .newPassword("NewSecret123!")
                    .build();

            assertThatThrownBy(() -> authService.resetPassword(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
        }

        @Test
        @DisplayName("resetPassword wrong code increments attempt counter")
        void resetPasswordWrongCodeIncrementsAttempts() {
            String hmac = authService.computeOtpHmac("654321");

            PasswordResetOtp otpRecord = PasswordResetOtp.builder()
                    .id(10L)
                    .email("user@pulseport.com")
                    .otpHash(hmac)
                    .expiresAt(Instant.now(fixedClock).plusSeconds(300))
                    .attempts(1)
                    .maxAttempts(5)
                    .build();

            when(otpRepository.findTopUnusedByEmail("user@pulseport.com")).thenReturn(Optional.of(otpRecord));

            ResetPasswordRequest request = ResetPasswordRequest.builder()
                    .email("user@pulseport.com")
                    .otp("111111")
                    .newPassword("NewSecret123!")
                    .build();

            assertThatThrownBy(() -> authService.resetPassword(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));

            assertThat(otpRecord.getAttempts()).isEqualTo(2);
            verify(otpRepository).save(otpRecord);
            verify(refreshTokenService, never()).revokeAllForUser(any());
        }

        @Test
        @DisplayName("resetPassword 6th attempt is blocked when max attempts (5) reached")
        void resetPasswordMaxAttemptsBlocked() {
            PasswordResetOtp otpRecord = PasswordResetOtp.builder()
                    .id(10L)
                    .email("user@pulseport.com")
                    .otpHash("some-hash")
                    .expiresAt(Instant.now(fixedClock).plusSeconds(300))
                    .attempts(5) // Max reached
                    .maxAttempts(5)
                    .build();

            when(otpRepository.findTopUnusedByEmail("user@pulseport.com")).thenReturn(Optional.of(otpRecord));

            ResetPasswordRequest request = ResetPasswordRequest.builder()
                    .email("user@pulseport.com")
                    .otp("123456")
                    .newPassword("NewSecret123!")
                    .build();

            assertThatThrownBy(() -> authService.resetPassword(request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Too many failed attempts");
        }

        @Test
        @DisplayName("resetPassword expired code fails")
        void resetPasswordExpiredCodeFails() {
            String hmac = authService.computeOtpHmac("123456");

            PasswordResetOtp otpRecord = PasswordResetOtp.builder()
                    .id(10L)
                    .email("user@pulseport.com")
                    .otpHash(hmac)
                    .expiresAt(Instant.now(fixedClock).minusSeconds(10)) // Already expired
                    .attempts(0)
                    .maxAttempts(5)
                    .build();

            when(otpRepository.findTopUnusedByEmail("user@pulseport.com")).thenReturn(Optional.of(otpRecord));

            ResetPasswordRequest request = ResetPasswordRequest.builder()
                    .email("user@pulseport.com")
                    .otp("123456")
                    .newPassword("NewSecret123!")
                    .build();

            assertThatThrownBy(() -> authService.resetPassword(request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("expired");
        }
    }

    @Nested
    @DisplayName("changePassword & me tests")
    class ChangePasswordAndMeTests {

        @Test
        @DisplayName("changePassword verifies old password, sets new password, clears mustChangePassword, revokes tokens, and returns new access token")
        void changePasswordSuccess() {
            User user = User.builder()
                    .id(7L)
                    .role(Role.GYM_OWNER)
                    .gymId(3L)
                    .passwordHash("old-hash")
                    .mustChangePassword(true)
                    .build();

            when(userRepository.findById(7L)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("OldPassword1!", "old-hash")).thenReturn(true);
            when(passwordEncoder.encode("NewPassword2@")).thenReturn("new-hash");
            when(jwtService.createAccessToken(7L, Role.GYM_OWNER, 3L, null, false)).thenReturn("fresh-new-token");
            when(refreshTokenService.create(7L)).thenReturn("fresh-refresh-token");

            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("OldPassword1!")
                    .newPassword("NewPassword2@")
                    .build();

            AuthService.ChangePasswordResult result = authService.changePassword(7L, request);

            assertThat(result.accessToken()).isEqualTo("fresh-new-token");
            assertThat(result.rawRefreshToken()).isEqualTo("fresh-refresh-token");
            assertThat(user.getPasswordHash()).isEqualTo("new-hash");
            assertThat(user.getMustChangePassword()).isFalse();
            verify(userRepository).save(user);
            // Old sessions revoked first, then this session gets a new refresh token
            var inOrder = inOrder(refreshTokenService);
            inOrder.verify(refreshTokenService).revokeAllForUser(7L);
            inOrder.verify(refreshTokenService).create(7L);
        }

        @Test
        @DisplayName("changePassword with incorrect old password throws INVALID_CREDENTIALS")
        void changePasswordWrongOldPassword() {
            User user = User.builder()
                    .id(7L)
                    .passwordHash("old-hash")
                    .build();

            when(userRepository.findById(7L)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("WrongPassword", "old-hash")).thenReturn(false);

            ChangePasswordRequest request = ChangePasswordRequest.builder()
                    .currentPassword("WrongPassword")
                    .newPassword("NewPassword2@")
                    .build();

            assertThatThrownBy(() -> authService.changePassword(7L, request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));

            verify(refreshTokenService, never()).revokeAllForUser(any());
        }

        @Test
        @DisplayName("me returns UserSummaryDto for valid user")
        void meSuccess() {
            User user = User.builder()
                    .id(8L)
                    .email("member@gym.com")
                    .fullName("John Member")
                    .role(Role.MEMBER)
                    .gymId(1L)
                    .branchId(2L)
                    .status("ACTIVE")
                    .uiLanguage("en")
                    .build();

            when(userRepository.findById(8L)).thenReturn(Optional.of(user));

            UserSummaryDto dto = authService.me(8L);

            assertThat(dto.id()).isEqualTo(8L);
            assertThat(dto.email()).isEqualTo("member@gym.com");
            assertThat(dto.role()).isEqualTo(Role.MEMBER);
        }
    }
}
