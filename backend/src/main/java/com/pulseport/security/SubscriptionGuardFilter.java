package com.pulseport.security;

import com.pulseport.common.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
@Slf4j
public class SubscriptionGuardFilter extends OncePerRequestFilter {

    private final GymStatusCache gymStatusCache;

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

        filterChain.doFilter(request, response);
    }
}
