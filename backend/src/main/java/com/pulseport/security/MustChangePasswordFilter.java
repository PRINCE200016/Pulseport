package com.pulseport.security;

import com.pulseport.common.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Blocks every authenticated request except change-password, me and logout while the access
 * token carries {@code mcp=true}. The flag comes from the token, so no database call is needed;
 * change-password issues a new token with {@code mcp=false}.
 */
@Component
@Slf4j
public class MustChangePasswordFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED_PATHS = Set.of(
            SecurityPaths.AUTH_CHANGE_PASSWORD,
            SecurityPaths.AUTH_ME,
            SecurityPaths.AUTH_LOGOUT
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication != null
                && authentication.getDetails() instanceof JwtService.AccessTokenClaims claims
                && claims.mustChangePassword()
                && !ALLOWED_PATHS.contains(SecurityPaths.path(request))) {
            log.debug("User {} must change password; access to {} blocked", claims.userId(), request.getRequestURI());
            SecurityResponseUtil.writeError(response, ErrorCode.PASSWORD_CHANGE_REQUIRED,
                    ErrorCode.PASSWORD_CHANGE_REQUIRED.getDefaultMessage());
            return;
        }

        filterChain.doFilter(request, response);
    }
}
