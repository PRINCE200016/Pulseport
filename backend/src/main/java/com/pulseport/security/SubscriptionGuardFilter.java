package com.pulseport.security;

import com.pulseport.common.ErrorCode;
import com.pulseport.gym.BranchStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

/**
 * Last filter of the chain for signed-in gym users (owners, branch admins, members):
 * <ol>
 *   <li>Gym status: BLOCKED / ON_HOLD / pending deletion are rejected (GYM_*, 403); GRACE adds the
 *       X-Gym-Status: GRACE header.</li>
 *   <li>Account state, so changes take effect on the next request rather than when the access token
 *       expires: a user who is no longer ACTIVE gets ACCOUNT_INACTIVE (403); a token whose branch or
 *       must-change-password flag no longer matches the account (branch change, password reset) gets
 *       TOKEN_INVALID (401), so the client signs in again.</li>
 *   <li>Branch status: a Branch Admin or Member of an INACTIVE branch gets BRANCH_INACTIVE (403).</li>
 * </ol>
 * Both lookups are cached ({@link GymStatusCache}, {@link AccountStateCache}) and evicted by the
 * services that change them.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SubscriptionGuardFilter extends OncePerRequestFilter {

    private final GymStatusCache gymStatusCache;
    private final AccountStateCache accountStateCache;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        Role role = TenantContext.getRole();
        Long gymId = TenantContext.getGymId();

        // Platform admin or unauthenticated requests are not subject to gym subscription block
        if (role == null || role == Role.PLATFORM_ADMIN || gymId == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String status = gymStatusCache.getStatus(gymId);
        if (status == null) {
            if (rejectStaleAccount(role, response)) {
                return;
            }
            filterChain.doFilter(request, response);
            return;
        }

        String upperStatus = status.toUpperCase();
        switch (upperStatus) {
            case "BLOCKED" -> {
                log.debug("Gym {} is BLOCKED; access denied", gymId);
                SecurityResponseUtil.writeError(response, ErrorCode.GYM_BLOCKED, "Gym service is blocked");
                return;
            }
            // PENDING and REJECTED gyms have no ACTIVE users in normal use; these guard stale tokens.
            case "PENDING" -> {
                SecurityResponseUtil.writeError(response, ErrorCode.ACCOUNT_PENDING, ErrorCode.ACCOUNT_PENDING.getDefaultMessage());
                return;
            }
            case "REJECTED" -> {
                SecurityResponseUtil.writeError(response, ErrorCode.GYM_REJECTED, ErrorCode.GYM_REJECTED.getDefaultMessage());
                return;
            }
            case "ON_HOLD" -> {
                log.debug("Gym {} is ON_HOLD; access denied", gymId);
                SecurityResponseUtil.writeError(response, ErrorCode.GYM_ON_HOLD, "Gym service is currently on hold");
                return;
            }
            case "DELETION_SCHEDULED", "DELETED", GymStatusCache.NOT_FOUND -> {
                log.debug("Gym {} is pending deletion; access denied", gymId);
                SecurityResponseUtil.writeError(response, ErrorCode.GYM_PENDING_DELETION, "Gym service is scheduled for deletion");
                return;
            }
            case "GRACE" -> {
                // Header X-Gym-Status: GRACE shows warning banner on frontend
                response.setHeader("X-Gym-Status", "GRACE");
            }
            default -> {
                // ACTIVE or other status
            }
        }

        if (rejectStaleAccount(role, response)) {
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean rejectStaleAccount(Role role, HttpServletResponse response) throws IOException {
        Optional<AccountStateCache.AccountState> account = accountStateCache.user(TenantContext.getUserId());
        if (account.isEmpty()) {
            SecurityResponseUtil.writeError(response, ErrorCode.TOKEN_INVALID, "Account no longer exists");
            return true;
        }
        AccountStateCache.AccountState state = account.get();
        if (!"ACTIVE".equalsIgnoreCase(state.status())) {
            SecurityResponseUtil.writeError(response, ErrorCode.ACCOUNT_INACTIVE, ErrorCode.ACCOUNT_INACTIVE.getDefaultMessage());
            return true;
        }
        if (!Objects.equals(state.branchId(), TenantContext.getBranchId())) {
            SecurityResponseUtil.writeError(response, ErrorCode.TOKEN_INVALID, "Your branch has changed. Please sign in again.");
            return true;
        }
        if (state.mustChangePassword() && !tokenRequiresPasswordChange()) {
            SecurityResponseUtil.writeError(response, ErrorCode.TOKEN_INVALID, "Your password was reset. Please sign in again.");
            return true;
        }
        if ((role == Role.BRANCH_ADMIN || role == Role.MEMBER) && state.branchId() != null
                && accountStateCache.branchStatus(state.branchId()).orElse(BranchStatus.INACTIVE) != BranchStatus.ACTIVE) {
            SecurityResponseUtil.writeError(response, ErrorCode.BRANCH_INACTIVE, ErrorCode.BRANCH_INACTIVE.getDefaultMessage());
            return true;
        }
        return false;
    }

    private static boolean tokenRequiresPasswordChange() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getDetails() instanceof JwtService.AccessTokenClaims claims
                && claims.mustChangePassword();
    }
}
