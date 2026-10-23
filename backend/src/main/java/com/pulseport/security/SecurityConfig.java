package com.pulseport.security;

import com.pulseport.common.ErrorCode;
import com.pulseport.common.RequestIdFilter;
import jakarta.servlet.Filter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Security filter chain.
 *
 * <p><b>Custom filter order.</b> All custom filters run inside the Spring Security chain, before
 * UsernamePasswordAuthenticationFilter, in exactly this order:</p>
 * <ol>
 *   <li>{@link RequestIdFilter}: assigns X-Request-Id; converts any exception escaping a later
 *       filter into the JSON error envelope.</li>
 *   <li>{@link OverloadProtectionFilter}: caps requests processed at once and rejects oversized
 *       bodies (RATE_LIMITED 429 with Retry-After / VALIDATION_ERROR 400), before any other work.</li>
 *   <li>{@link RateLimitFilter}: Bucket4j limits on login and forgot-password (RATE_LIMITED, 429).
 *       Runs before authentication so rejected requests cost no BCrypt or token work.</li>
 *   <li>{@link JwtAuthFilter}: validates the access token, fills TenantContext and the
 *       SecurityContext (TOKEN_EXPIRED / TOKEN_INVALID, 401).</li>
 *   <li>{@link ApiRateLimitFilter}: general budget per signed-in user, or per IP when anonymous
 *       (RATE_LIMITED, 429). Runs after authentication so it can key on the user.</li>
 *   <li>{@link MustChangePasswordFilter}: while the token claim mcp=true, only change-password,
 *       me and logout are allowed (PASSWORD_CHANGE_REQUIRED, 403).</li>
 *   <li>{@link TenantFilterEnabler}: binds a per-request EntityManager with the Hibernate
 *       tenantFilter / branchFilter enabled for the caller's role.</li>
 *   <li>{@link SubscriptionGuardFilter}: rejects BLOCKED / ON_HOLD / pending-deletion gyms
 *       (GYM_*, 403) and adds X-Gym-Status: GRACE.</li>
 * </ol>
 * <p>Every rejection by these filters, the entry point and the access-denied handler is written by
 * {@link SecurityResponseUtil} as the standard JSON envelope, never HTML or an empty body.</p>
 *
 * <p>The filters are Spring beans, so Boot would also register each one as a servlet filter outside
 * this chain. {@link #disableServletRegistration} switches that off so each runs exactly once, here.</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final RequestIdFilter requestIdFilter;
    private final OverloadProtectionFilter overloadProtectionFilter;
    private final RateLimitFilter rateLimitFilter;
    private final JwtAuthFilter jwtAuthFilter;
    private final ApiRateLimitFilter apiRateLimitFilter;
    private final MustChangePasswordFilter mustChangePasswordFilter;
    private final TenantFilterEnabler tenantFilterEnabler;
    private final SubscriptionGuardFilter subscriptionGuardFilter;
    private final String frontendOrigin;

    public SecurityConfig(RequestIdFilter requestIdFilter,
                          OverloadProtectionFilter overloadProtectionFilter,
                          RateLimitFilter rateLimitFilter,
                          JwtAuthFilter jwtAuthFilter,
                          ApiRateLimitFilter apiRateLimitFilter,
                          MustChangePasswordFilter mustChangePasswordFilter,
                          TenantFilterEnabler tenantFilterEnabler,
                          SubscriptionGuardFilter subscriptionGuardFilter,
                          @Value("${app.cors.frontend-origin:http://localhost:5173}") String frontendOrigin) {
        this.requestIdFilter = requestIdFilter;
        this.overloadProtectionFilter = overloadProtectionFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.jwtAuthFilter = jwtAuthFilter;
        this.apiRateLimitFilter = apiRateLimitFilter;
        this.mustChangePasswordFilter = mustChangePasswordFilter;
        this.tenantFilterEnabler = tenantFilterEnabler;
        this.subscriptionGuardFilter = subscriptionGuardFilter;
        this.frontendOrigin = frontendOrigin;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        // D8: no usable bearer token on a protected endpoint. INVALID_CREDENTIALS is
                        // reserved for the login form; TOKEN_INVALID sends the client to refresh/login.
                        .authenticationEntryPoint((request, response, authException) ->
                                SecurityResponseUtil.writeError(response, ErrorCode.TOKEN_INVALID, "Authentication required"))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                SecurityResponseUtil.writeError(response, ErrorCode.FORBIDDEN, "Access denied"))
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/health",
                                "/api/v1/public/**",
                                "/api/v1/auth/**",
                                "/api/v1/internal/**",
                                // Background health sync authenticates with its own device token (M7.12)
                                "/api/v1/device/health-sync",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**",
                                "/actuator/health",
                                "/actuator/info",
                                "/error"
                        ).permitAll()
                        // Role areas are also enforced here, before request binding and validation, so a
                        // caller without the role gets 403 instead of learning validation rules. Controllers
                        // repeat the check with @PreAuthorize.
                        .requestMatchers("/api/v1/platform/**").hasRole(Role.PLATFORM_ADMIN.name())
                        .requestMatchers("/api/v1/owner/**").hasRole(Role.GYM_OWNER.name())
                        .requestMatchers("/api/v1/manage/**").hasAnyRole(Role.GYM_OWNER.name(), Role.BRANCH_ADMIN.name())
                        .requestMatchers("/api/v1/me/**").hasRole(Role.MEMBER.name())
                        .anyRequest().authenticated()
                );

        // Order: RequestIdFilter -> OverloadProtectionFilter -> RateLimitFilter -> JwtAuthFilter
        //        -> ApiRateLimitFilter -> MustChangePasswordFilter -> TenantFilterEnabler
        //        -> SubscriptionGuardFilter   (see class Javadoc)
        http
                .addFilterBefore(requestIdFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(overloadProtectionFilter, RequestIdFilter.class)
                .addFilterAfter(rateLimitFilter, OverloadProtectionFilter.class)
                .addFilterAfter(jwtAuthFilter, RateLimitFilter.class)
                .addFilterAfter(apiRateLimitFilter, JwtAuthFilter.class)
                .addFilterAfter(mustChangePasswordFilter, ApiRateLimitFilter.class)
                .addFilterAfter(tenantFilterEnabler, MustChangePasswordFilter.class)
                .addFilterAfter(subscriptionGuardFilter, TenantFilterEnabler.class);

        return http.build();
    }

    @Bean
    public FilterRegistrationBean<RequestIdFilter> requestIdFilterRegistration() {
        return disableServletRegistration(requestIdFilter);
    }

    @Bean
    public FilterRegistrationBean<OverloadProtectionFilter> overloadProtectionFilterRegistration() {
        return disableServletRegistration(overloadProtectionFilter);
    }

    @Bean
    public FilterRegistrationBean<ApiRateLimitFilter> apiRateLimitFilterRegistration() {
        return disableServletRegistration(apiRateLimitFilter);
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration() {
        return disableServletRegistration(rateLimitFilter);
    }

    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration() {
        return disableServletRegistration(jwtAuthFilter);
    }

    @Bean
    public FilterRegistrationBean<MustChangePasswordFilter> mustChangePasswordFilterRegistration() {
        return disableServletRegistration(mustChangePasswordFilter);
    }

    @Bean
    public FilterRegistrationBean<TenantFilterEnabler> tenantFilterEnablerRegistration() {
        return disableServletRegistration(tenantFilterEnabler);
    }

    @Bean
    public FilterRegistrationBean<SubscriptionGuardFilter> subscriptionGuardFilterRegistration() {
        return disableServletRegistration(subscriptionGuardFilter);
    }

    private static <T extends Filter> FilterRegistrationBean<T> disableServletRegistration(T filter) {
        FilterRegistrationBean<T> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(frontendOrigin.split(","))
                .map(String::trim)
                .toList();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Cron-Key", "X-Request-Id", "Accept"));
        configuration.setExposedHeaders(List.of("X-Request-Id", "X-Gym-Status", "Retry-After"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }
}
