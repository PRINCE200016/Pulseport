package com.pulseport.security;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Validates the access token and populates {@link TenantContext} and the Spring Security context.
 * Requests without a bearer token pass through unauthenticated; Spring Security then decides
 * whether the endpoint is public. Public auth endpoints ignore the header entirely
 * ({@link SecurityPaths#ignoresBearerToken}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SecurityPaths.ignoresBearerToken(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7).trim();
        JwtService.AccessTokenClaims claims;

        try {
            claims = jwtService.parseAccessToken(token);
        } catch (BusinessException ex) {
            log.debug("JWT validation failed: {}", ex.getMessage());
            SecurityResponseUtil.writeError(response, ex.getErrorCode(), ex.getMessage());
            return;
        } catch (Exception ex) {
            log.warn("Unexpected JWT parsing error: {}", ex.getMessage());
            SecurityResponseUtil.writeError(response, ErrorCode.TOKEN_INVALID, "Invalid access token");
            return;
        }

        TenantContext.set(claims.userId(), claims.role(), claims.gymId(), claims.branchId());

        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                claims.userId(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + claims.role().name()))
        );
        authentication.setDetails(claims);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
